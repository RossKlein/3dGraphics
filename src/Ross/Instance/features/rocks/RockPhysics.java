package Ross.Instance.features.rocks;

import Ross.Modules.physics.Collider;
import Ross.Modules.physics.Group;
import Ross.Modules.physics.PhysicsFeature;
import Ross.Modules.physics.Reach;
import Ross.Modules.physics.Solid;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.scatter.Squares;
import Ross.Modules.world.terrain.placement.PlateLie;
import Ross.Modules.world.terrain.placement.RockPacking;
import Ross.Modules.world.terrain.placement.RockTile;
import Ross.Modules.world.terrain.stream.LandBelow;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The rocks as something to touch, from the meshes that are drawn. A copy shares the finest mesh of its kind. Where the vertex shader
 * moves the points of a single rock, that is done here as well: the undersides that are let down and the foot that flows into the ground,
 * for large rocks close by; and plates always, as they are bent by tens of metres. All constants of that are those of
 * {@code rock/instanced.glsl} and have to stay the same.
 */
final class RockPhysics implements PhysicsFeature<RockPhysics.Rock> {

    /** One rock of a square. @param level of a plate, that of its mesh; of others {@link #OWN} or {@link #SHARED} */
    record Rock(SquareKey square, int index, int level) { }

    private static final int OWN = 0, SHARED = 1;

    /** Metres from what moves within which a large rock has a shape of its own, how many times as far that stays, and metres per second from which on there is none. */
    private static final double OWN_WITHIN = 25, STAYS = 1.5, FAST = 200;
    /** Metres within which a plate has its finest mesh and the next. From {@link #FAST} on it has neither, and from the other on a simpler one still, metres per second. */
    private static final double[] PLATE_WITHIN = {15, 60};
    private static final double   VERY_FAST    = 500;

    /** Metres that a rock may reach from its origin, for each of its size, and those that a plate is bent. */
    private static final double REACHES = 1.6;

    /** The points of one level of a kind. @param broad normals where they are asked for, or null */
    private record Mesh(float[] positions, float[] broad, int[] indices) { }

    private final RockCatalog         catalog;
    private final Squares             squares;
    private final Supplier<LandBelow> land;

    /** By kind: what the copies share, null for plates; and what single ones are made from, finest first, null for the small. */
    private final Solid[]  shared;
    private final Mesh[][] meshes;

    /** @param land one for each that asks, to be used on any thread */
    RockPhysics(RockCatalog catalog, Squares squares, Supplier<LandBelow> land) {
        this.catalog = catalog;
        this.squares = squares;
        this.land    = land;
        this.shared  = new Solid[catalog.kinds().size()];
        this.meshes  = new Mesh[shared.length][];
    }

    @Override public Group group() { return Group.SOLID; }

    /** Takes over the shape of a kind. On a worker, for each kind once, before the world is shown. */
    void add(RockKind kind, ScatterModel model) {
        if (isPlate(kind)) {
            meshes[kind.id()] = model.levels().stream().limit(4).map(level -> mesh(level, false)).toArray(Mesh[]::new);
            return;
        }
        Mesh finest = mesh(model.levels().get(0), isLarge(kind));
        shared[kind.id()] = new Solid(finest.positions, finest.indices);
        if (isLarge(kind)) meshes[kind.id()] = new Mesh[] {finest};
    }

    private static boolean isPlate(RockKind kind) { return kind.form() == RockKind.Form.PLATE; }

    private static boolean isLarge(RockKind kind) { return kind.size().ordinal() <= RockSize.LARGE.ordinal(); }

    /** Unpacks what {@link RockVertices} has packed. */
    private static Mesh mesh(ScatterModel.Level level, boolean normals) {
        ByteBuffer in    = level.vertices().duplicate().order(ByteOrder.nativeOrder());
        int        count = in.remaining() / RockVertices.STRIDE, start = in.position();
        float[]    positions = new float[3 * count], broad = normals ? new float[3 * count] : null;
        for (int v = 0; v < count; v++) {
            for (int i = 0; i < 3; i++) positions[3 * v + i] = in.getFloat(start + v * RockVertices.STRIDE + 4 * i);
            if (!normals) continue;
            int    word = in.getInt(start + v * RockVertices.STRIDE + 16);
            double x = Math.max(-1, (word << 22 >> 22) / 511.0), y = Math.max(-1, (word << 12 >> 22) / 511.0), z = 1 - Math.abs(x) - Math.abs(y);
            if (z < 0) {
                double folded = (1 - Math.abs(y)) * (x < 0 ? -1 : 1);
                y = (1 - Math.abs(x)) * (y < 0 ? -1 : 1);
                x = folded;
            }
            double length = Math.sqrt(x * x + y * y + z * z);
            broad[3 * v]     = (float) (x / length);
            broad[3 * v + 1] = (float) (y / length);
            broad[3 * v + 2] = (float) (z / length);
        }
        ByteBuffer order   = level.indices().duplicate().order(ByteOrder.nativeOrder());
        int[]      indices = new int[order.remaining() / Short.BYTES];
        for (int i = 0; i < indices.length; i++) indices[i] = order.getShort() & 0xFFFF;
        return new Mesh(positions, broad, indices);
    }

    // ---- Which rocks ---------------------------------------------------------

    private record Near(Rock rock, double away) { }

    @Override
    public List<Rock> near(Reach reach, Predicate<Rock> made) {
        List<Near> found = new ArrayList<>();
        double[]   ball  = new double[4];
        for (RockSize size : RockSize.values()) {
            double out = reach.thick() + size.metres * REACHES + (size == RockSize.COLOSSAL ? PlateLie.FURTHEST : 0), side = size.tile;
            int fromX = (int) Math.floor((reach.x() + Math.min(0, reach.alongX()) - out) / side), toX = (int) Math.floor((reach.x() + Math.max(0, reach.alongX()) + out) / side);
            int fromZ = (int) Math.floor((reach.z() + Math.min(0, reach.alongZ()) - out) / side), toZ = (int) Math.floor((reach.z() + Math.max(0, reach.alongZ()) + out) / side);
            for (int z = fromZ; z <= toZ; z++) {
                for (int x = fromX; x <= toX; x++) {
                    SquareKey key = new SquareKey(size, x, z);
                    RockTile tile = (RockTile) squares.square(key);
                    if (tile == null || tile.count() == 0) continue;
                    double wide = out - reach.thick();
                    if (reach.away(new Reach.Box(key.minX() - wide, tile.minY(), key.minZ() - wide, key.minX() + side + wide, tile.maxY(), key.minZ() + side + wide)) > 0) continue;
                    for (int i = 0; i < tile.count(); i++) {
                        ball(tile, i, ball);
                        if (reach.away(ball[0], ball[1], ball[2], ball[3]) > 0) continue;
                        double away = reach.near(ball[0], ball[1], ball[2], ball[3]);
                        found.add(new Near(new Rock(key, i, level(tile, i, away, reach.speed(), key, made)), away));
                    }
                }
            }
        }
        found.sort(Comparator.comparingDouble(Near::away));
        return found.stream().map(Near::rock).toList();
    }

    private int level(RockTile tile, int i, double away, double speed, SquareKey key, Predicate<Rock> made) {
        int kind = tile.kind()[i] & 0xFFFF;
        if (shared[kind] == null) {
            int level = speed >= VERY_FAST ? 3 : speed >= FAST ? 2 : 0;
            while (level < 2 && away > PLATE_WITHIN[level] * (made.test(new Rock(key, i, level)) ? STAYS : 1)) level++;
            return Math.min(level, meshes[kind].length - 1);
        }
        if (meshes[kind] == null || speed >= FAST) return SHARED;
        return away < OWN_WITHIN * (made.test(new Rock(key, i, OWN)) ? STAYS : 1) ? OWN : SHARED;
    }

    /** A ball in the world that holds a rock: its middle and radius, metres. */
    private void ball(RockTile tile, int i, double[] to) {
        float[] place = tile.place();
        int     at    = i * RockTile.PLACE;
        Solid   solid = shared[tile.kind()[i] & 0xFFFF];
        to[0] = to[1] = to[2] = 0;
        if (solid == null) {
            to[3] = tile.radius()[i];
        } else {
            float[] box = solid.box();
            double scale = place[at + 3], dropped = RockPacking.dropped(tile.look()[i * RockTile.LOOK + 5]);
            Solid.rotate(turn(tile, i), scale * (box[0] + box[3]) / 2, scale * (box[1] + box[4]) / 2, scale * (box[2] + box[5]) / 2, to);
            to[3] = scale * Math.sqrt(square(box[3] - box[0]) + square(box[4] - box[1]) + square(box[5] - box[2])) / 2 + dropped;
        }
        to[0] += tile.key().minX() + place[at];
        to[1] += place[at + 1];
        to[2] += tile.key().minZ() + place[at + 2];
    }

    private static double square(double x) { return x * x; }

    private static double[] turn(RockTile tile, int i) {
        int      xy = tile.look()[i * RockTile.LOOK], zw = tile.look()[i * RockTile.LOOK + 1];
        double[] q = {(short) xy, xy >> 16, (short) zw, zw >> 16};
        double length = Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]);
        for (int k = 0; k < 4; k++) q[k] /= length;
        return q;
    }

    @Override
    public double away(Reach reach, Rock rock) {
        RockTile tile = (RockTile) squares.square(rock.square);
        if (tile == null) return Double.MAX_VALUE;
        double[] ball = new double[4];
        ball(tile, rock.index, ball);
        return reach.away(ball[0], ball[1], ball[2], ball[3]);
    }

    @Override public boolean same(Rock one, Rock other) { return one.index == other.index && one.square.equals(other.square); }

    // ---- Their shapes --------------------------------------------------------

    @Override
    public Collider make(Rock rock) {
        RockTile tile = (RockTile) squares.square(rock.square);
        if (tile == null) return null;
        int      i = rock.index, at = i * RockTile.PLACE, kind = tile.kind()[i] & 0xFFFF;
        double   x = tile.key().minX() + tile.place()[at], y = tile.place()[at + 1], z = tile.key().minZ() + tile.place()[at + 2], scale = tile.place()[at + 3];
        double[] turn = turn(tile, i);
        if (shared[kind] == null) {
            Mesh mesh = meshes[kind][rock.level];
            return Solid.single(bent(mesh, tile, i, x, y, z, scale, turn), mesh.indices, x, y, z, rock.level);
        }
        if (rock.level == SHARED) return shared[kind].copy(x, y, z, turn, scale, scale, SHARED);
        Mesh mesh = meshes[kind][0];
        return Solid.single(moved(mesh, tile, i, x, y, z, scale, turn), mesh.indices, x, y, z, OWN);
    }

    private static final double BAND = 0.2, BAND_MOST = 8, SPREAD = 0.4, SETTLE = 0.6, TUCKED = 0.35;
    private static final double SIDE_FROM = 0.15, UNDER_FROM = 0.8;

    /** As the main function of the shader does it for all but plates, with its {@code flowed}. */
    private float[] moved(Mesh mesh, RockTile tile, int i, double x, double y, double z, double scale, double[] turn) {
        LandBelow ground  = land.get();
        int[]     look    = tile.look();
        double    dropped = RockPacking.dropped(look[i * RockTile.LOOK + 5]), soil = (look[i * RockTile.LOOK + 4] >>> 24) / 255.0;
        double    size    = catalog.kinds().get(tile.kind()[i] & 0xFFFF).size().metres * scale, band = Math.min(BAND * size, BAND_MOST);
        double[]  middle  = new double[3], at = new double[3], broad = new double[3];
        Solid.rotate(turn, 0, 0.4 * size, 0, middle);
        float[] out = new float[mesh.positions.length];
        for (int v = 0; v < out.length; v += 3) {
            Solid.rotate(turn, mesh.positions[v] * scale, mesh.positions[v + 1] * scale, mesh.positions[v + 2] * scale, at);
            if (dropped > 0) {
                Solid.rotate(turn, mesh.broad[v], mesh.broad[v + 1], mesh.broad[v + 2], broad);
                double down = dropped * smooth(SIDE_FROM, UNDER_FROM, -broad[1]);
                double inX = middle[0] - at[0], inZ = middle[2] - at[2], in = TUCKED / Math.max(Math.hypot(inX, inZ), 0.25 * size);
                at[0] += down * inX * in;
                at[1] -= down;
                at[2] += down * inZ * in;
            }
            flow(ground, at, middle, size, band, soil, x, y, z);
            for (int k = 0; k < 3; k++) out[v + k] = (float) at[k];
        }
        return out;
    }

    private static void flow(LandBelow ground, double[] at, double[] middle, double size, double band, double soil, double x, double y, double z) {
        if (!ground.at(x + at[0], z + at[2])) return;
        double under = ground.height(), above = y + at[1] - under;
        if (above >= band || above <= -2 * band) return;
        double soft = yielding(under, ground.rock(), ground.loose(), soil) * smooth(1.5, 6, size);
        if (soft <= 0) return;
        double low  = 1 - Math.max(0, Math.min(1, above / band));
        double push = SPREAD * band * low * low * smooth(-2, -0.5, above / band) * soft * (1 - 0.85 * smooth(0.6, 1.4, ground.steep()));
        double awayX = at[0] - middle[0], awayZ = at[2] - middle[2], length = Math.max(Math.hypot(awayX, awayZ), 0.25 * size);
        awayX *= push / length;
        awayZ *= push / length;
        double drop = ground.at(x + at[0] + awayX, z + at[2] + awayZ) ? ground.height() - under : 0;
        double kept = 1 - smooth(0.25 * band, band, Math.abs(drop));
        if (above > 0) {
            double s = above / band;
            above += (band * s * s * (2 - s) - above) * SETTLE * soft;
        }
        at[0] += awayX * kept;
        at[1]  = under + drop * kept + above - y;
        at[2] += awayZ * kept;
    }

    /** As in {@code common/ground.glsl}. */
    private static double yielding(double height, double rock, double loose, double soil) {
        double dry = smooth(0.3, 2, height), high = smooth(6, 12, height), held = soil > 0 ? 1 : smooth(0.35, 0.7, rock) * high;
        double shelf = rock * (1 - smooth(5, 11, height));
        return dry * held * (1 - loose * (1 - high)) * (1 - shelf);
    }

    private static final double SUNK = -4, CALM = 0.30, BROKEN = 0.6, CALM_CELL = 128, FACE = 4.5;

    /** As the shader does it for plates, with its {@code bent}. */
    private float[] bent(Mesh mesh, RockTile tile, int i, double x, double y, double z, double scale, double[] turn) {
        LandBelow ground = land.get();
        int       block  = tile.look()[i * RockTile.LOOK + 2] * PlateLie.WORDS;
        double[]  facing = new double[3], plane = new double[3], lie = new double[4];
        Solid.rotate(turn, 0, 0, 1, facing);
        float[] out = new float[mesh.positions.length];
        for (int v = 0; v < out.length; v += 3) {
            double px = mesh.positions[v], py = mesh.positions[v + 1], pz = mesh.positions[v + 2];
            Solid.rotate(turn, px * scale, py * scale, 0, plane);
            double relief = CALM + (BROKEN - CALM) * smooth(0.5, 0.8, noise(x + plane[0], y + plane[1], z + plane[2]));
            relief = 1 + (relief - 1) * smooth(-1, 1, pz);
            double depth = scale * (FACE + (pz - FACE) * relief);
            lie(tile.lies(), block, px, py, lie);
            double whole = lie[1], footX = plane[0] + facing[0] * lie[0], footY = plane[1] + facing[1] * lie[0], footZ = plane[2] + facing[2] * lie[0];
            if (ground.at(x + footX, z + footZ)) {
                double height = ground.height() - y, sunk = Math.min(footY, height);
                footY = sunk + (height - sunk) * smooth(0, 0.2, whole);
            }
            double stand = depth <= SUNK ? depth : SUNK + (depth - SUNK) * whole;
            double landX = lie[2], landZ = lie[3], landY = Math.sqrt(Math.max(1 - landX * landX - landZ * landZ, 0));
            double length = Math.sqrt(landX * landX + landY * landY + landZ * landZ);
            double wayX = landX / length + (facing[0] - landX / length) * whole, wayY = landY / length + (facing[1] - landY / length) * whole,
                   wayZ = landZ / length + (facing[2] - landZ / length) * whole;
            double by = stand / Math.sqrt(wayX * wayX + wayY * wayY + wayZ * wayZ);
            out[v]     = (float) (footX + wayX * by);
            out[v + 1] = (float) (footY + wayY * by);
            out[v + 2] = (float) (footZ + wayZ * by);
        }
        return out;
    }

    /** How a plate lies at a point of its mesh: metres out to the ground, how much it stands out, x and z of the ground's normal. */
    private static void lie(int[] lies, int block, double x, double y, double[] to) {
        int    side = PlateLie.SIDE;
        double fx = Math.max(0, Math.min(side - 1, (x / PlateLie.HALF_WIDTH * 0.5 + 0.5) * (side - 1))), fy = Math.max(0, Math.min(side - 1, (y / PlateLie.HALF_HEIGHT * 0.5 + 0.5) * (side - 1)));
        int    cx = Math.min((int) fx, side - 2), cy = Math.min((int) fy, side - 2);
        fx -= cx;
        fy -= cy;
        to[0] = to[1] = to[2] = to[3] = 0;
        for (int k = 0; k < 4; k++) {
            double share = (k % 2 == 0 ? 1 - fx : fx) * (k / 2 == 0 ? 1 - fy : fy);
            int    at    = block + 2 * ((cy + k / 2) * side + cx + k % 2), one = lies[at], two = lies[at + 1];
            to[0] += share * signed(one) * PlateLie.FURTHEST;
            to[1] += share * (one >>> 16) / 65535.0;
            to[2] += share * signed(two);
            to[3] += share * signed(two >> 16);
        }
    }

    private static double signed(int half) { return Math.max(-1, (short) half / 32767.0); }

    /** {@code worldNoise} of the shader, at a place in the world. */
    private static double noise(double x, double y, double z) {
        x /= CALM_CELL;
        y /= CALM_CELL;
        z /= CALM_CELL;
        int    cx = (int) Math.floor(x), cy = (int) Math.floor(y), cz = (int) Math.floor(z);
        double tx = smooth(0, 1, x - cx), ty = smooth(0, 1, y - cy), tz = smooth(0, 1, z - cz), sum = 0;
        for (int k = 0; k < 8; k++) {
            sum += hash(cx + (k & 1), cy + (k >> 1 & 1), cz + (k >> 2)) * ((k & 1) == 0 ? 1 - tx : tx) * ((k >> 1 & 1) == 0 ? 1 - ty : ty) * (k >> 2 == 0 ? 1 - tz : tz);
        }
        return sum;
    }

    /** {@code rockHash} of {@code common/hash.glsl}. */
    private static double hash(int x, int y, int z) {
        int n = x * (int) 1597334677L ^ y * (int) 3812015801L ^ z * (int) 2798796415L;
        n = (n ^ n >>> 15) * (int) 2246822519L;
        return (n >>> 8) / 16777216.0;
    }

    private static double smooth(double from, double to, double x) {
        double t = Math.max(0, Math.min(1, (x - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }

    @Override
    public void close() {
        for (Solid solid : shared) if (solid != null) solid.close();
    }
}
