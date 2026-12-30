package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSettings;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * What the rules share: which rock of the library to take, how to turn it, how to set it in the ground and how much
 * soil lies against it.
 *
 * <p>A rock is taken to be an ellipsoid inside the box its settings promise, standing on the middle of the bottom of
 * that box as its mesh does. Its middle is put straight above or below the spot, so that it stays in the spot's square.
 */
final class Laying {

    /** Metres over which stretches of another style than the world's usual one come and go, and how rare they are. */
    private static final double STYLE_SIZE = 600, OTHER_STYLE = 0.68;
    /** Metres over which the common lean of the layers changes, and the most it is, as a rise per metre. */
    private static final double LEAN_SIZE = 350, LEAN = 0.14;
    /** The share of the soil's full amount that still lies on rocks on sheer ground. */
    private static final double SHEER_SOIL = 0.25;
    /** The rise per metre of the normal's level part from which soil no longer follows the slope of the ground. */
    private static final double SHEER = 0.64;
    /** Degrees of slope from which no soil lies on the rocks of a mountain either, where its ground is bare. */
    private static final double BARE_MOUNTAIN = 33;
    /** How far out a seated rock's sides are looked at, in half widths and depths. */
    private static final double SEATED = 0.85;
    /** Half heights below its middle down to which a seated rock is in the ground at least: more than its lowest third. */
    private static final double SUNK_TO = 0.15;
    /** The most pushes, and the metres of a seated rock's top that must be left above the ground. */
    private static final int ROUNDS = 8;
    private static final double LEAST_SHOWN = 4;
    /** Half heights that the top of a rock standing in a cliff is below the rim at least. */
    private static final double BELOW_RIM = 0.1;
    /** Metres across from which a rock is too broad for soil to be painted up to a plane. */
    private static final double BROAD = 60;
    /** How much soil lies on an outcrop. */
    private static final double OVERGROWN = 0.75;
    /** Rocks whose tops are lower than this never show. */
    private static final double DEEPEST = -6;
    /**
     * Share of its thickness by which every rock reaches into the ground, however the ground curves, and the least in
     * metres: a mesh does not fill its box, so small rocks need more than their share.
     */
    private static final double GRIP = 0.4, LEAST_GRIP = 0.3;

    /** Metres that the front of a plate stands out of its plane at the most. */
    private static final double PLATE_DEPTH = 9;

    private Laying() { }

    /** Half the width, height and depth of a rock's mesh in metres, about. */
    static double[] half(RockKind kind) {
        RockSettings settings = kind.settings();
        double s = settings.size() / 2;
        double tall = settings.body().tall(), deep = settings.body().deep();
        return switch (kind.form()) {
            case FACE    -> new double[] {1.45 * s, s, 0.7 * s};
            case CLUSTER -> new double[] {0.8 * s, 0.7 * s, 0.75 * s};
            case SLAB    -> new double[] {s, 0.85 * s * tall, s * deep};
            case BROKEN  -> new double[] {s, s * tall, s * deep};
            case BOULDER, TALL -> new double[] {0.92 * s, 0.88 * s * tall, 0.92 * s * deep};
            // about its origin, which is in its middle, so its front is no deeper than this either way
            case PLATE   -> new double[] {s, s * tall, PLATE_DEPTH};
        };
    }

    /** Metres from a mesh's origin up its own upright axis to the middle of the rock. */
    static double rise(RockKind kind) {
        return kind.form() == RockKind.Form.PLATE ? 0 : half(kind)[1];
    }

    /**
     * One of the rocks of the spot's size, in the style of its stretch of land.
     *
     * @param weights how much each {@link RockKind.Form} is wanted, by ordinal; forms a size does not have are left out
     * @param n       which random number of the spot to use
     */
    static RockKind pick(Spot spot, double[] weights, int n) {
        List<RockKind> group = spot.catalog.kinds(spot.size, style(spot));
        // a rule names only the forms up to the last that it wants
        int[] count = new int[RockKind.Form.values().length];
        for (RockKind kind : group) count[kind.form().ordinal()]++;
        double total = 0;
        for (int form = 0; form < weights.length; form++) if (count[form] > 0) total += weights[form];

        double left = spot.random(n) * total;
        for (RockKind kind : group) {
            int form = kind.form().ordinal();
            if (form >= weights.length) continue;
            left -= weights[form] / count[form];
            if (left < 0) return kind;
        }
        return group.get(group.size() - 1);
    }

    /** The world's lead style on most stretches; chosen by place and not by rock, so that a cliff is of one stone. */
    private static RockKind.Style style(Spot spot) {
        RockKind.Style lead = spot.catalog.character().lead();
        RockKind.Style[] styles = RockKind.Style.values();
        for (int other = 1; other < styles.length; other++) {
            if (Hash.noise(spot.seed, other, spot.x, spot.z, STYLE_SIZE) > OTHER_STYLE + 0.06 * other) {
                return styles[(lead.ordinal() + other) % styles.length];
            }
        }
        return lead;
    }

    /**
     * From the mesh to the world: first turned about its upright axis, then tipped so that up comes to
     * {@code (upX, 1, upZ)}.
     *
     * @param heading angle about the upright axis that the front (+z) faces, 0 towards +z
     */
    static double[] turn(double heading, double upX, double upZ) {
        double length = Math.sqrt(upX * upX + 1 + upZ * upZ);
        // half way between straight up and the wanted up, which turns one into the other
        double ax = upZ / length, az = -upX / length, aw = 1 + 1 / length;
        double norm = Math.sqrt(ax * ax + az * az + aw * aw);
        ax /= norm;
        az /= norm;
        aw /= norm;
        double by = Math.sin(heading / 2), bw = Math.cos(heading / 2);
        return new double[] {ax * bw - az * by, aw * by, ax * by + az * bw, aw * bw};
    }

    /**
     * A turn that brings the flat face on top of a rock level, for the forms that {@link RockKind#top} is for.
     *
     * @param offX rise per metre that it is off level, as is {@code offZ}
     */
    static double[] level(RockKind kind, double heading, double offX, double offZ) {
        double[] face = kind.top();
        // tipped against the way that the face leans in the mesh
        double s = Math.sin(heading), c = Math.cos(heading);
        return turn(heading, offX - (face[0] * c + face[2] * s) / face[1], offZ - (face[2] * c - face[0] * s) / face[1]);
    }

    /** {@code turn} after a turn of {@code roll} radians about the mesh's own z axis. */
    static double[] rolled(double[] turn, double roll) {
        double s = Math.sin(roll / 2), c = Math.cos(roll / 2);
        return new double[] {turn[0] * c + turn[1] * s, turn[1] * c - turn[0] * s,
                             turn[2] * c + turn[3] * s, turn[3] * c - turn[2] * s};
    }

    /**
     * A turn for a rock that belongs to the bedrock: front down the slope, layers near level, leaning as all rocks
     * around it do.
     *
     * @param yaw    most radians that the front strays from downhill
     * @param follow share of the way from upright to the ground's normal
     * @param out    further lean down the slope, as a rise per metre
     */
    static double[] bedded(Spot spot, double yaw, double follow, double out, int n) {
        double level = Math.sqrt(spot.nx * spot.nx + spot.nz * spot.nz);
        double downX = level > 1e-3 ? spot.nx / level : 0, downZ = level > 1e-3 ? spot.nz / level : 1;
        double heading = Math.atan2(downX, downZ) + yaw * (2 * spot.random(n) - 1);
        double tip = Math.tan(follow * Math.acos(spot.ny));
        double leanX = LEAN * (2 * Hash.noise(spot.seed, 11, spot.x, spot.z, LEAN_SIZE) - 1);
        double leanZ = LEAN * (2 * Hash.noise(spot.seed, 12, spot.x, spot.z, LEAN_SIZE) - 1);
        return turn(heading, leanX + downX * (tip + out), leanZ + downZ * (tip + out));
    }

    /** A turn for a rock that has fallen: any heading, tipped up to {@code tip} radians any way. */
    static double[] fallen(Spot spot, double tip, int n) {
        double angle = 2 * Math.PI * spot.random(n), amount = Math.tan(tip * spot.random(n + 1));
        return turn(2 * Math.PI * spot.random(n + 2), amount * Math.cos(angle), amount * Math.sin(angle));
    }

    /**
     * Sets a rock into the ground at the spot and adds it, unless nothing of it would ever be seen.
     *
     * @param hidden share of the rock's thickness, measured along the ground's normal, that is below the ground
     */
    static void lay(Spot spot, RockKind kind, double[] turn, double scale, double hidden, List<PlacedRock> out) {
        set(spot, kind, turn, scale, middle(spot, kind, turn, scale, hidden), soil(spot), out);
    }

    /** As {@link #lay}, for an outcrop that the soil has grown over wherever it is not too steep for it. */
    static void layOvergrown(Spot spot, RockKind kind, double[] turn, double scale, double hidden,
                             List<PlacedRock> out) {
        int soil = spot.sandy || spot.height < 0.4 ? soil(spot) : RockPacking.soil(spot.soil, OVERGROWN);
        set(spot, kind, turn, scale, middle(spot, kind, turn, scale, hidden), soil, out);
    }

    /**
     * Adds a rock with its middle at {@code x, middle, z}, after pushing it the way {@code dx, dy, dz}, which leads into
     * the ground, until the lower part of its front, and of its back if {@code bothSides}, is below the ground: no
     * underside of it shows then. It is left out if nothing of its top would be left to see.
     */
    static void seat(Spot spot, RockKind kind, double[] turn, double scale, double x, double middle, double z,
                     double dx, double dy, double dz, boolean bothSides, List<PlacedRock> out) {
        double[] half = half(kind);
        double hx = half[0] * scale, hy = half[1] * scale, hz = half[2] * scale;
        // how much higher than the ground a point gets less for every metre of the push
        double gain = dx == 0 && dz == 0 ? 1 : 1 / Math.max(spot.ny, 0.3);
        double pushed = 0;
        for (int round = 0; ; round++) {
            // a rock belongs to the square that its spot is in
            x = within(x, spot.x, spot.size.tile);
            z = within(z, spot.z, spot.size.tile);
            double above = 0;
            for (int back = bothSides ? -1 : 1; back <= 1; back += 2) {
                for (int side = -2; side <= 2; side++) {
                    double[] p = rotate(turn, side * SEATED / 2 * hx, -SUNK_TO * hy, back * SEATED * hz);
                    above = Math.max(above, middle + p[1] - spot.ground.height(x + p[0], z + p[2]));
                }
            }
            if (above <= 0) break;
            if (round == ROUNDS || pushed > 2 * Math.max(hy, hz)) return;
            double by = above / gain + 0.3;
            x += dx * by;
            middle += dy * by;
            z += dz * by;
            pushed += by;
        }
        double[] top = rotate(turn, 0, hy, SEATED * hz);
        if (middle + top[1] - spot.ground.height(x + top[0], z + top[2]) < LEAST_SHOWN) return;
        double[] up = rotate(turn, 0, hy, 0);
        out.add(new PlacedRock(kind, x - up[0], middle - up[1], z - up[2], turn, scale, soil(spot)));
    }

    /** {@code v}, or if it is outside the square of side {@code tile} that {@code spot} is in, the nearest place in it. */
    private static double within(double v, double spot, int tile) {
        double from = Math.floor(spot / tile) * tile;
        return Math.max(from + 0.1, Math.min(from + tile - 0.1, v));
    }

    /** The height of the middle of a rock of which the share {@code hidden} is below the ground. */
    private static double middle(Spot spot, RockKind kind, double[] turn, double scale, double hidden) {
        double thick = thickness(spot, half(kind), turn, scale);
        // straight up or down by this much is along the normal by the wanted depth, and keeps the middle on the spot
        return spot.height + thick * (1 - 2 * hidden) / Math.max(spot.ny, 0.4);
    }

    /**
     * Stands a rock upright on a bank, so that its front comes out of the slope as a sheer face and rocks further up
     * stand on it like the next course of a wall.
     *
     * @param raised how far its top is above the ground at the spot, in half heights
     */
    static void stand(Spot spot, RockKind kind, double[] turn, double scale, double raised, List<PlacedRock> out) {
        double[] half = half(kind);
        double hy = half[1] * scale;
        // below the rim behind it, or the cliff would grow a parapet and hide the flat tops there
        double rim = spot.heightUphill(Math.min(Spot.FOOT_REACH, 2 * half[2] * scale + 4));
        double top = Math.min(spot.height + raised * hy, rim - BELOW_RIM * hy);
        set(spot, kind, turn, scale, top - hy, soil(spot), out);
    }

    /** Half of how thick a rock is across the ground at the spot. */
    private static double thickness(Spot spot, double[] half, double[] turn, double scale) {
        double[] m = rotate(inverse(turn), spot.nx, spot.ny, spot.nz);
        return scale * Math.sqrt(sq(m[0] * half[0]) + sq(m[1] * half[1]) + sq(m[2] * half[2]));
    }

    /** Adds the rock with its middle at the height {@code middle}, or lower if the ground would not hold it there. */
    static void set(Spot spot, RockKind kind, double[] turn, double scale, double middle, int soil,
                    List<PlacedRock> out) {
        double[] half = half(kind);
        double hx = half[0] * scale, hy = half[1] * scale, hz = half[2] * scale;
        double[] m = rotate(inverse(turn), spot.nx, spot.ny, spot.nz);
        double thick = thickness(spot, half, turn, scale);

        // ground that curves away may leave a rock set this way in the air: its deepest point must be in the ground
        double[] deep = rotate(turn, -m[0] * hx * hx / thick, -m[1] * hy * hy / thick, -m[2] * hz * hz / thick);
        double[] bottom = rotate(turn, 0, -hy, 0);
        double sunk = Math.max(spot.ground.height(spot.x + deep[0], spot.z + deep[2]) - (middle + deep[1]),
                spot.ground.height(spot.x + bottom[0], spot.z + bottom[2]) - (middle + bottom[1]));
        double needed = Math.max(LEAST_GRIP, GRIP * Math.min(thick, hy));
        if (sunk < needed) middle -= needed - sunk;

        if (middle + hy < DEEPEST || middle + Math.max(hy, thick) < spot.height - 0.2 * thick) return;

        double[] up = rotate(turn, 0, hy, 0);
        out.add(new PlacedRock(kind, spot.x - up[0], middle - up[1], spot.z - up[2], turn, scale, soil));
    }

    /**
     * Whether the ground at a spot is so steep that soil cannot be painted up to the plane that touches it: the ground
     * soon curves away below such a plane and would leave sheets of soil standing on the rock.
     */
    static boolean sheer(Spot spot) {
        return spot.nx * spot.nx + spot.nz * spot.nz > SHEER * SHEER || bareMountain(spot);
    }

    private static boolean bareMountain(Spot spot) {
        // under the largest rocks no plane follows the ground, whatever its slope
        return spot.mountain > SteepRule.MOUNTAIN && (spot.size.metres > BROAD
                || spot.slope > BARE_MOUNTAIN && spot.ground.bare(spot.x, spot.z) > 0.5);
    }

    private static double[] inverse(double[] q) { return new double[] {-q[0], -q[1], -q[2], q[3]}; }

    static double[] rotate(double[] q, double x, double y, double z) {
        double tx = 2 * (q[1] * z - q[2] * y), ty = 2 * (q[2] * x - q[0] * z), tz = 2 * (q[0] * y - q[1] * x);
        return new double[] {x + q[3] * tx + q[1] * tz - q[2] * ty,
                             y + q[3] * ty + q[2] * tx - q[0] * tz,
                             z + q[3] * tz + q[0] * ty - q[1] * tx};
    }

    /** None on sand and under water, where rock ends in a hard line, and little on sheer faces. */
    static int soil(Spot spot) {
        if (spot.sandy || spot.height < 0.4 || bareMountain(spot)) return RockPacking.soil(spot.soil, 0);
        double amount = 0.35 + 0.55 * spot.random(31);
        return RockPacking.soil(spot.soil, amount * (SHEER_SOIL + (1 - SHEER_SOIL) * smoothstep(0.35, 0.75, spot.ny)));
    }

    private static double sq(double v) { return v * v; }
}
