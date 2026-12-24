package Ross.Instance.features.rocks;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.InstanceBuffer;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ShadowFrame;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockCharacter;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockMesh;
import Ross.Modules.rock.RockSize;
import Ross.Modules.shaders.RockShader;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.world.terrain.placement.RockKey;
import Ross.Modules.world.terrain.placement.RockTile;
import Ross.Modules.world.terrain.placement.RockTiles;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.lwjgl.opengl.GL33.glBindVertexArray;

/**
 * Draws every rock in sight with two calls.
 *
 * <p>Each frame the squares within reach of each size are looked up, and every rock of those in view is tested by
 * itself, given a level of detail and counted in the bucket of its mesh. The instance records are then written bucket
 * by bucket, one draw command to a bucket, nearest first within each so that they hide what is behind them. The rocks
 * that are dissolving have buckets of their own, after all the others, and are drawn by a second program. Everything is
 * kept in flat arrays that are reused, so a frame allocates nothing.
 *
 * <p>For each layer of the shadow map the same is done over again with the layer's box in place of the view, since what
 * is behind the camera casts shadows too. Levels of detail are still those of the camera, or rocks would shade
 * themselves.
 *
 * <p>The shader meets the rocks with the {@link DrawnGround}, so this draws after the terrain.
 */
public final class RockRenderer implements RenderFeature {

    /**
     * A rock of the library, not yet on the GPU.
     *
     * @param levels finest first
     * @param centre of a sphere that holds every level, from the mesh's origin
     * @param min    corner of the box round the finest level, from the mesh's origin
     * @param max    the opposite corner
     */
    record Rock(List<Level> levels, float[] centre, float radius, float[] min, float[] max) {

        /** One level of detail, packed. */
        record Level(ByteBuffer vertices, ByteBuffer indices, double cell) { }

        /** Packs the meshes of one rock, finest first. Makes no GL calls, so it runs on a worker. */
        static Rock of(RockMesh[] meshes) {
            float[] min = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
            float[] max = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
            for (RockMesh mesh : meshes) {
                float[] p = mesh.positions();
                for (int i = 0; i < p.length; i++) {
                    min[i % 3] = Math.min(min[i % 3], p[i]);
                    max[i % 3] = Math.max(max[i % 3], p[i]);
                }
            }
            float[] centre = { (min[0] + max[0]) / 2, (min[1] + max[1]) / 2, (min[2] + max[2]) / 2 };

            double      furthest = 0;
            List<Level> levels   = new ArrayList<>(meshes.length);
            for (RockMesh mesh : meshes) {
                float[] p = mesh.positions();
                for (int i = 0; i < p.length; i += 3) {
                    double x = p[i] - centre[0], y = p[i + 1] - centre[1], z = p[i + 2] - centre[2];
                    furthest = Math.max(furthest, x * x + y * y + z * z);
                }
                levels.add(new Level(RockVertices.vertices(mesh), RockVertices.indices(mesh), mesh.cell()));
            }
            // The finest alone, which the others stay close to.
            float[] low  = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
            float[] high = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
            float[] fine = meshes[0].positions();
            for (int i = 0; i < fine.length; i++) {
                low[i % 3]  = Math.min(low[i % 3], fine[i]);
                high[i % 3] = Math.max(high[i % 3], fine[i]);
            }
            return new Rock(levels, centre, (float) Math.sqrt(furthest), low, high);
        }
    }

    /** A rock of the library on the GPU. */
    private record Kind(MeshPool.Range[] levels, float[] cells,
                        float x, float y, float z, float radius, float metres, boolean plate, int bed) {

        /** How much further than its mesh says a placed copy may reach. */
        float bend() { return plate ? RockShader.BEND : 0; }
    }

    private static final RockSize[] SIZES = RockSize.values();

    /** A coarse surface is off by roughly this much of its cell. */
    private static final double ERROR_PER_CELL   = 0.35;
    private static final double MAX_ERROR_PIXELS = 2.5;

    /** The last share of a size's reach over which its rocks dissolve. */
    private static final float FADE_SHARE = 0.15f;

    /** Metres; see {@link RockShader#loadCamera}. */
    private static final double ANCHOR_STEP = 4096;

    /** Bands of distance that rocks are put in order by, each about an eighth further off than the one before. */
    private static final int BANDS = 128;

    private static final int INITIAL_INSTANCES = 1 << 14;
    private static final int INITIAL_COMMANDS  = 1 << 9;

    private final RockTiles     tiles;
    private final RockCatalog   catalog;
    private final DrawnGround   ground;
    private final Kind[]        kinds;
    private int                 levelCount = 1;

    private RockShader     shader;
    private RockShader     dissolving;
    private RockShader     depth;
    private MeshPool       pool;
    private InstanceBuffer instances;
    /** Written for one layer of the shadow map after another, apart from the screen's so that neither waits. */
    private InstanceBuffer casters;
    private InstanceBuffer written;     // whichever of the two the last gathering went into

    /** The keys last looked up, per size, so that asking again allocates nothing. */
    private final RockKey[][] keys   = new RockKey[SIZES.length][];
    private final int[]       window = new int[SIZES.length];

    // The rocks in view this frame, in the order they were found.
    private RockTile[] seenTiles = new RockTile[64];
    private int        seenTileCount;
    private int[]      seenTile   = new int[INITIAL_INSTANCES];
    private int[]      seenRock   = new int[INITIAL_INSTANCES];
    private int[]      seenBucket = new int[INITIAL_INSTANCES];
    private float[]    seenX      = new float[INITIAL_INSTANCES];
    private float[]    seenY      = new float[INITIAL_INSTANCES];
    private float[]    seenZ      = new float[INITIAL_INSTANCES];
    private float[]    seenFade   = new float[INITIAL_INSTANCES];
    private int[]      seenBand   = new int[INITIAL_INSTANCES];
    private int        seen;

    /** The rocks in view, nearest first. */
    private int[]       order = new int[INITIAL_INSTANCES];
    private final int[] bands = new int[BANDS];

    /**
     * Per bucket, which is a level and a kind, first of the rocks fully there and then of the dissolving ones: how many
     * rocks, then where the next one's record goes.
     */
    private int[] buckets = new int[0];
    private int   commands;
    private int   solidCommands;    // the first of them, of the rocks that are fully there

    /** The four sides of what is being gathered for, camera-relative: inward unit normal and distance, as ShadowFrame. */
    private final float[] planes = new float[16];
    private boolean       casting;          // gathering for the shadow map
    private float         smallestRadius;   // below which a rock would not show in it

    // Of this frame.
    private double cameraX, cameraY, cameraZ;
    private float  errorDistance;   // metres at which one metre of error is as small as is allowed

    RockRenderer(RockCatalog catalog, RockTiles tiles, DrawnGround ground) {
        this.ground  = ground;
        this.catalog = catalog;
        this.tiles   = tiles;
        this.kinds   = new Kind[catalog.kinds().size()];
        for (int i = 0; i < SIZES.length; i++) {
            window[i] = 2 * (SIZES[i].reach / SIZES[i].tile) + 4;
            keys[i]   = new RockKey[window[i] * window[i]];
        }
    }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation and uploads (GL thread) ----------------------------

    @Override
    public void init(GpuScope gpu) {
        RockCharacter character = catalog.character();
        shader = gpu.own(RockShader.instanced(character.dry(), character.damp()), RockShader::exit);
        dissolving = gpu.own(RockShader.dissolving(character.dry(), character.damp()), RockShader::exit);
        pool   = gpu.own(new MeshPool(RockVertices.STRIDE, RockVertices.LAYOUT), MeshPool::dispose);
        instances = gpu.own(new InstanceBuffer(RockShader.INSTANCE_BYTES, INITIAL_INSTANCES, INITIAL_COMMANDS),
                InstanceBuffer::dispose);
        depth   = gpu.own(RockShader.shadow(character.dry(), character.damp()), RockShader::exit);
        casters = gpu.own(new InstanceBuffer(RockShader.INSTANCE_BYTES, INITIAL_INSTANCES, INITIAL_COMMANDS),
                InstanceBuffer::dispose);
    }

    void upload(RockKind kind, Rock rock) {
        if (rock == null) return;
        MeshPool.Range[] levels = new MeshPool.Range[rock.levels().size()];
        float[]          cells  = new float[levels.length];
        for (int i = 0; i < levels.length; i++) {
            Rock.Level level = rock.levels().get(i);
            levels[i] = pool.add(level.vertices(), level.indices());
            cells[i]  = (float) level.cell();
        }
        float[] c = rock.centre();
        kinds[kind.id()] = new Kind(levels, cells, c[0], c[1], c[2], rock.radius(), (float) kind.size().metres,
                kind.form() == RockKind.Form.PLATE, packBed(kind.bed()));
        levelCount = Math.max(levelCount, levels.length);
    }

    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public void draw(RenderFrame frame) {
        if (prepare(frame.view(), frame.height()) > 0) submit();
    }

    /**
     * Picks the rocks in view and writes their records and draw commands.
     *
     * @param frameHeight pixels
     * @return how many rocks there are to draw
     */
    int prepare(FrameSnapshot view, int frameHeight) {
        look(view, frameHeight);
        sides(view.view(), view.projection());
        casting = false;
        smallestRadius = 0;
        return gatherAll(instances);
    }

    /** As {@link #prepare}, for the rocks that cast into one layer of the shadow map. */
    int prepareShadow(ShadowFrame shadow) {
        look(shadow.view(), shadow.height());
        System.arraycopy(shadow.planes(), 0, planes, 0, planes.length);
        casting = true;
        smallestRadius = shadow.texel();    // less than two texels across
        return gatherAll(casters);
    }

    private void look(FrameSnapshot view, int frameHeight) {
        Vec3f camera = view.cameraPos();
        cameraX = camera.x();
        cameraY = camera.y();
        cameraZ = camera.z();
        errorDistance = (float) (ERROR_PER_CELL / MAX_ERROR_PIXELS * view.projection().m11() * frameHeight / 2.0);
    }

    private int gatherAll(InstanceBuffer into) {
        written = into;
        int bucketCount = 2 * levelCount * kinds.length;
        if (buckets.length != bucketCount) buckets = new int[bucketCount];
        else Arrays.fill(buckets, 0);
        Arrays.fill(bands, 0);
        seen = 0;
        seenTileCount = 0;
        commands = 0;
        for (int i = 0; i < SIZES.length; i++) gather(i);
        if (seen > 0) write();
        // Squares that are dropped must not be held on to.
        Arrays.fill(seenTiles, 0, seenTileCount, null);
        return seen;
    }

    /** Draws what {@link #prepare} wrote. */
    void submit() {
        int anchorX = (int) (Math.floor(cameraX / ANCHOR_STEP) * ANCHOR_STEP);
        int anchorZ = (int) (Math.floor(cameraZ / ANCHOR_STEP) * ANCHOR_STEP);
        ground.bind();
        pool.bind();
        long offset = written.bind(RockShader.INSTANCES);
        draw(casting ? depth : shader, anchorX, anchorZ, offset, solidCommands);
        draw(dissolving, anchorX, anchorZ, offset + (long) solidCommands * InstanceBuffer.COMMAND_BYTES,
                commands - solidCommands);
        written.end(RockShader.INSTANCES);
        glBindVertexArray(0);
        ground.unbind();
    }

    @Override
    public void renderShadow(ShadowFrame shadow) {
        if (prepareShadow(shadow) > 0) submit();
    }

    private void draw(RockShader program, int anchorX, int anchorZ, long offset, int count) {
        if (count == 0) return;
        program.startShader();
        program.loadCamera(anchorX, anchorZ,
                (float) (cameraX - anchorX), (float) cameraY, (float) (cameraZ - anchorZ));
        pool.drawIndirect(offset, count);
        program.stopShader();
    }

    // ---- Culling ----------------------------------------------------------

    /** The sides of the view: the last row of projection times view, plus and minus each of the first two. */
    private void sides(Mat4f v, Mat4f p) {
        for (int plane = 0; plane < 4; plane++) {
            int   row  = plane / 2;
            float sign = plane % 2 == 0 ? 1 : -1;
            float a = (row == 0 ? p.m00() : p.m10()) * sign + p.m30();
            float b = (row == 0 ? p.m01() : p.m11()) * sign + p.m31();
            float c = (row == 0 ? p.m02() : p.m12()) * sign + p.m32();
            float x = a * v.m00() + b * v.m10() + c * v.m20();
            float y = a * v.m01() + b * v.m11() + c * v.m21();
            float z = a * v.m02() + b * v.m12() + c * v.m22();
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            planes[4 * plane]     = x / length;
            planes[4 * plane + 1] = y / length;
            planes[4 * plane + 2] = z / length;
            planes[4 * plane + 3] = 0;      // through the camera
        }
    }

    private boolean sphereInView(float x, float y, float z, float radius) {
        float[] p = planes;
        return p[0]  * x + p[1]  * y + p[2]  * z + p[3]  >= -radius
            && p[4]  * x + p[5]  * y + p[6]  * z + p[7]  >= -radius
            && p[8]  * x + p[9]  * y + p[10] * z + p[11] >= -radius
            && p[12] * x + p[13] * y + p[14] * z + p[15] >= -radius;
    }

    /** Whether any of the box can be seen: for each side, its corner furthest inwards is tried. */
    private boolean boxInView(float x0, float y0, float z0, float x1, float y1, float z1) {
        float[] p = planes;
        for (int i = 0; i < 16; i += 4) {
            float a = p[i], b = p[i + 1], c = p[i + 2];
            if (a * (a > 0 ? x1 : x0) + b * (b > 0 ? y1 : y0) + c * (c > 0 ? z1 : z0) + p[i + 3] < 0) return false;
        }
        return true;
    }

    /** Looks at the squares of one size around the camera. */
    private void gather(int sizeIndex) {
        RockSize size  = SIZES[sizeIndex];
        double   tile  = size.tile;
        double   reach = size.reach;
        double   slack = 2 * size.metres;      // how far a rock may stick out of its square, before it is looked up
        int      wide  = window[sizeIndex];
        RockKey[] known = keys[sizeIndex];

        int x0 = (int) Math.floor((cameraX - reach - slack) / tile);
        int x1 = (int) Math.floor((cameraX + reach + slack) / tile);
        int z0 = (int) Math.floor((cameraZ - reach - slack) / tile);
        int z1 = (int) Math.floor((cameraZ + reach + slack) / tile);
        for (int z = z0; z <= z1; z++) {
            double dz = Math.max(0, Math.max(z * tile - cameraZ, cameraZ - (z + 1) * tile));
            for (int x = x0; x <= x1; x++) {
                double dx  = Math.max(0, Math.max(x * tile - cameraX, cameraX - (x + 1) * tile));
                double far = reach + slack;
                if (dx * dx + dz * dz > far * far) continue;

                int     slot = Math.floorMod(z, wide) * wide + Math.floorMod(x, wide);
                RockKey key  = known[slot];
                if (key == null || key.x() != x || key.z() != z) known[slot] = key = new RockKey(size, x, z);
                RockTile found = tiles.rocks(key);
                if (found != null && found.count() > 0) look(found, size);
            }
        }
    }

    /** Tests every rock of one square and notes those in view. */
    private void look(RockTile tile, RockSize size) {
        float[] radii   = tile.radius();
        float   largest = 0;
        for (float r : radii) largest = Math.max(largest, r);

        RockKey key     = tile.key();
        float   cornerX = (float) (key.minX() - cameraX);
        float   cornerZ = (float) (key.minZ() - cameraZ);
        // Plates are of the largest size only, and leave their square and its heights as far as they are bent.
        float   bend    = size == RockSize.COLOSSAL ? RockShader.BEND : 0;
        float   margin  = 1.5f * largest + bend;
        if (!boxInView(cornerX - margin, (float) (tile.minY() - cameraY) - bend, cornerZ - margin,
                       cornerX + size.tile + margin, (float) (tile.maxY() - cameraY) + bend,
                       cornerZ + size.tile + margin)) {
            return;
        }

        int count = tile.count();
        reserve(seen + count);
        if (seenTileCount == seenTiles.length) seenTiles = Arrays.copyOf(seenTiles, 2 * seenTileCount);
        int tileIndex = seenTileCount;
        seenTiles[seenTileCount++] = tile;

        short[] kind  = tile.kind();
        float[] place = tile.place();
        int[]   look  = tile.look();
        // Differences of large numbers are taken once per square, in double, so that nothing shakes far out.
        double  fromX = key.minX() - cameraX;
        double  fromZ = key.minZ() - cameraZ;
        float   reach = size.reach;
        float   fadeLength = FADE_SHARE * reach;

        for (int i = 0; i < count; i++) {
            Kind k = kinds[kind[i] & 0xFFFF];
            if (k == null) continue;
            int   at    = i * RockTile.PLACE;
            float x     = (float) (fromX + place[at]);
            float y     = (float) (place[at + 1] - cameraY);
            float z     = (float) (fromZ + place[at + 2]);
            float scale = place[at + 3];
            float radius = k.radius * scale;
            if (radius < smallestRadius) continue;

            float bound = radius + k.bend();

            // Cheaply first: most of what is too far is so wherever the rock's middle is turned to.
            float roughly = reach + bound + (Math.abs(k.x) + Math.abs(k.y) + Math.abs(k.z)) * scale;
            if (x * x + y * y + z * z > roughly * roughly) continue;

            // The middle of the sphere, turned as the rock is.
            int   first  = look[i * RockTile.LOOK];
            int   second = look[i * RockTile.LOOK + 1];
            float qx = (short) first * (1f / 32767), qy = (first >> 16) * (1f / 32767);
            float qz = (short) second * (1f / 32767), qw = (second >> 16) * (1f / 32767);
            float vx = k.x * scale, vy = k.y * scale, vz = k.z * scale;
            float tx = 2 * (qy * vz - qz * vy), ty = 2 * (qz * vx - qx * vz), tz = 2 * (qx * vy - qy * vx);
            float mx = x + vx + qw * tx + qy * tz - qz * ty;
            float my = y + vy + qw * ty + qz * tx - qx * tz;
            float mz = z + vz + qw * tz + qx * ty - qy * tx;

            float squared = mx * mx + my * my + mz * mz;
            if (squared >= reach * reach || !sphereInView(mx, my, mz, bound)) continue;
            float distance = (float) Math.sqrt(squared);

            // From the surface, not the middle: the near side of a large rock is what shows its coarseness.
            float nearest = distance - radius;
            float perCell = scale * errorDistance;
            int   level   = k.cells.length - 1;
            while (level > 0 && k.cells[level] * perCell >= nearest) level--;

            float fade   = casting ? 1 : Math.min(1f, (reach - distance) / fadeLength);
            int   bucket = level * kinds.length + (kind[i] & 0xFFFF) + (fade < 1 ? levelCount * kinds.length : 0);
            buckets[bucket]++;
            // The exponent and two more bits of the squared distance: a logarithm for next to nothing.
            int band = Math.max(0, Math.min(BANDS - 1, (Float.floatToRawIntBits(squared) >>> 21) - (127 << 2)));
            bands[band]++;
            seenBand[seen]   = band;
            seenTile[seen]   = tileIndex;
            seenRock[seen]   = i;
            seenBucket[seen] = bucket;
            seenX[seen]      = x;
            seenY[seen]      = y;
            seenZ[seen]      = z;
            seenFade[seen]   = fade;
            seen++;
        }
    }

    /** The size of a record: its sign tells the shader whether it is a plate. */
    private static float size(Kind kind, float scale) {
        return (kind.plate ? -kind.metres : kind.metres) * scale;
    }

    /** The upper half of a record's last word: x and z of the beds' normal, a signed byte each. */
    private static int packBed(float[] bed) {
        return (Math.round(bed[0] * 127) & 0xFF) << 16 | (Math.round(bed[2] * 127) & 0xFF) << 24;
    }

    private void reserve(int rocks) {
        if (rocks <= seenRock.length) return;
        int length = Math.max(rocks, 2 * seenRock.length);
        seenTile   = Arrays.copyOf(seenTile, length);
        seenRock   = Arrays.copyOf(seenRock, length);
        seenBucket = Arrays.copyOf(seenBucket, length);
        seenX      = Arrays.copyOf(seenX, length);
        seenY      = Arrays.copyOf(seenY, length);
        seenZ      = Arrays.copyOf(seenZ, length);
        seenFade   = Arrays.copyOf(seenFade, length);
        seenBand   = Arrays.copyOf(seenBand, length);
        order      = new int[length];
    }

    // ---- Writing ----------------------------------------------------------

    /** Sorts by counting: first where each bucket starts, then every record straight to its place. */
    private void write() {
        solidCommands = 0;
        for (int b = 0; b < buckets.length; b++) {
            if (buckets[b] == 0) continue;
            commands++;
            if (b < buckets.length / 2) solidCommands++;
        }
        written.begin(seen, commands);
        sort();

        // Finest levels first, which are mostly the nearest, so that they hide what is drawn after them.
        long command = written.commands();
        int  start   = 0;
        for (int b = 0; b < buckets.length; b++) {
            int count = buckets[b];
            if (count == 0) continue;
            MeshPool.Range mesh = kinds[b % kinds.length].levels[b / kinds.length % levelCount];
            MemoryUtil.memPutInt(command, mesh.indexCount());
            MemoryUtil.memPutInt(command + 4, count);
            MemoryUtil.memPutInt(command + 8, mesh.firstIndex());
            MemoryUtil.memPutInt(command + 12, mesh.baseVertex());
            MemoryUtil.memPutInt(command + 16, start);
            command += InstanceBuffer.COMMAND_BYTES;
            buckets[b] = start;
            start += count;
        }

        long records = written.records();
        for (int n = 0; n < seen; n++) {
            int      i     = order[n];
            RockTile tile  = seenTiles[seenTile[i]];
            int      rock  = seenRock[i];
            int[]    look  = tile.look();
            int      at    = rock * RockTile.LOOK;
            float    scale = tile.place()[rock * RockTile.PLACE + 3];

            long to = records + (long) buckets[seenBucket[i]]++ * RockShader.INSTANCE_BYTES;
            MemoryUtil.memPutFloat(to, seenX[i]);
            MemoryUtil.memPutFloat(to + 4, seenY[i]);
            MemoryUtil.memPutFloat(to + 8, seenZ[i]);
            MemoryUtil.memPutFloat(to + 12, scale);
            MemoryUtil.memPutInt(to + 16, look[at]);
            MemoryUtil.memPutInt(to + 20, look[at + 1]);
            MemoryUtil.memPutInt(to + 24, look[at + 4]);
            MemoryUtil.memPutFloat(to + 28, seenFade[i]);
            MemoryUtil.memPutFloat(to + 32, size(kinds[tile.kind()[rock] & 0xFFFF], scale));
            int   dampness = Math.round(Math.max(0, Math.min(1, Float.intBitsToFloat(look[at + 5]))) * 65535);
            MemoryUtil.memPutInt(to + 36, dampness | kinds[tile.kind()[rock] & 0xFFFF].bed);
        }
    }

    /** Puts {@link #order} nearest first, by counting. */
    private void sort() {
        int start = 0;
        for (int b = 0; b < BANDS; b++) {
            int count = bands[b];
            bands[b] = start;
            start += count;
        }
        for (int i = 0; i < seen; i++) order[bands[seenBand[i]]++] = i;
    }
}
