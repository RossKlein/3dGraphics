package Ross.Modules.world.terrain.noise;

/**
 * Noise with edges: ordinary noise looks soft and rounded, which rock is not. Besides smooth noise it has creases,
 * which have crests, and blocks, which have flat tops and short slopes between them. Both are only as sharp as points
 * can hold, since steeper shapes come out of a height grid as saw teeth.
 *
 * <p>Every use has its own layer number, listed below, so that no two move together. Holds no other state.
 *
 * <p>Every method takes the {@link Detail} of the points asked for, and fades what they cannot show to its average.
 */
public final class RockNoise {

    // ---- Layers -----------------------------------------------------------
    // Creases take one number per octave, hence the gaps. Renumbering changes every world.

    // Cliff outline and height
    public static final int WARP_X = 0, WARP_Z = 1;
    public static final int DAMP = 2;

    // Faces of mountains. Where a corner lies takes two numbers, one for each way
    public static final int FACET_X = 3, FACET_Z = 12;
    public static final int MOUNTAIN_CORNERS = 19, MOUNTAIN_CORNERS_HEIGHT = 21;
    public static final int MOUNTAIN_FACES = 22, MOUNTAIN_FACES_HEIGHT = 24;
    public static final int CLIFF_HEIGHT = 4, CLIFF_HEIGHT_DETAIL = 5;
    public static final int CHARACTER_A = 6, CHARACTER_A_DETAIL = 7, CHARACTER_B = 8, CHARACTER_B_DETAIL = 9;
    public static final int HEADLAND_CELLS = 10, BUTTRESS_CELLS = 11;
    public static final int RIBS = 13, GULLIES = 16;

    // Cliff face and rim
    public static final int LEDGE_WIDTH = 18;
    public static final int RIM_EDGE = 25, RIM_PATCHES = 26;

    // Inland
    public static final int ROLL = 35, ROLL_DETAIL = 36;
    public static final int MOUNTAIN_WARP_X = 37, MOUNTAIN_WARP_X_DETAIL = 38;
    public static final int MOUNTAIN_WARP_Z = 39, MOUNTAIN_WARP_Z_DETAIL = 40;
    public static final int RIDGES = 41, SPURS = 44;
    public static final int SIDE_SPURS = 43, FLANKS = 46, SIDE_GULLIES = 47, SUMMITS = 48;

    // Sea floor and soil
    public static final int REEF = 49, SOIL_X = 50, SOIL_Z = 51, SOIL_BEND_X = 52, SOIL_BEND_Z = 53;

    public static final int SHELVES = 54, SHELVES_STRAY = 55, SHELF_SOILS = 56, RAMPS = 57, RAMPS_STRAY = 58;
    public static final int CLEFTS = 59, CLEFT_LINES = 60, PERCHES = 61, PERCH_X = 62, PERCH_Z = 63, PERCH_SIZE = 64, PERCH_EDGE = 65;
    // Streams and ponds
    public static final int WATER_RUNS = 66, WATER_EDGE = 67, WATER_BENDS = 68, RIVER_SHORES = 69;
    // Dunes
    public static final int DUNES = 70, DUNE_BENDS = 71, DUNE_GAPS = 72, DUNE_HILLS = 73, DUNE_HUMMOCKS = 74;
    // How well things grow
    public static final int LUSH = 75;
    // Sea floor
    public static final int SEA_SWELLS = 76;
    public static final int SHINGLE = 77, SHINGLE_EDGE = 78;
    private static final int LAYERS = 79;

    /** The measured average of one octave of {@link #crease}. */
    private static final double CREASE_AVERAGE = 0.43;

    /**
     * Squared distance in cells beyond which {@link #blocks} gives a cell no weight. Every point has a middle nearer,
     * and none further out than the 4x4 cells around it is nearer.
     */
    private static final double BLOCK_REACH = 2.56;

    private final long[] seeds = new long[LAYERS];

    public RockNoise(long seed) {
        // Salted, or these layers would repeat those of HashNoise for the same world
        long base = mix(seed ^ 0x5851F42D4C957F2DL);
        for (int layer = 0; layer < LAYERS; layer++) seeds[layer] = mix(base + (layer + 1) * 0x9E3779B97F4A7C15L);
    }

    /** Ordinary noise with features about {@code size} metres across, -1 to 1. */
    public double smooth(int layer, double size, double x, double z, Detail detail) {
        double shown = detail.shown(size);
        return shown == 0 ? 0 : shown * raw(layer, size, x, z);
    }

    /**
     * 0 to 1, with a crest at 1. Each octave is finer and shows mostly on the crests of the one before.
     *
     * @param rounding metres over which the crest is rounded off to either side, about
     */
    public double crease(int layer, double size, int octaves, double x, double z, double rounding, Detail detail) {
        double sum = 0, total = 0, amplitude = 1, crest = 1;
        for (int octave = 0; octave < octaves; octave++) {
            double v = CREASE_AVERAGE;
            if (detail.shown(size) > 0) {
                // Not the faded noise: noise faded to 0 would come out here as a crest
                double fold = Math.abs(raw(layer + octave, size, x, z)) * 1.25;
                double round = Math.max(detail.crestRounding(size), 3 * rounding / size);
                if (fold < round) fold = (fold * fold / round + round) / 2;
                // The floor of the valley, where the fold reaches 1, is rounded as well
                double over = fold - 1 + round;
                if (over > 0) fold = over < 2 * round ? fold - over * over / (4 * round) : 1;
                v = detail.fade(1 - Math.min(1, fold), CREASE_AVERAGE, size);
            }
            sum += v * amplitude * crest;
            total += amplitude;
            crest = 0.35 + 0.65 * v;
            amplitude *= 0.5;
            size /= 2.2;
        }
        return sum / total;
    }

    /**
     * Irregular blocks about {@code size} metres across, each with its own value from 0 to 1, sloping from one to the
     * next. The value and its slope have no steps or kinks anywhere.
     *
     * @param softness how far a block reaches into its neighbours: around 0.2 the slopes take half a block
     */
    public double blocks(int layer, double size, double x, double z, double softness, Detail detail) {
        if (detail.shown(size) == 0) return 0.5;

        long seed = seeds[layer];
        double u = x / size, v = z / size;
        // The 4x4 cells around the point, which include every middle within reach
        long i = (long) Math.floor(u - 0.5) - 1, j = (long) Math.floor(v - 0.5) - 1;

        double sum = 0, total = 0;
        for (int b = 0; b < 4; b++) {
            for (int a = 0; a < 4; a++) {
                long h = corner(seed, i + a, j + b);
                double px = i + a + jitterX(h) - u, pz = j + b + jitterZ(h) - v;
                double squared = px * px + pz * pz;
                if (squared >= BLOCK_REACH) continue;
                // Brought to nothing at the reach, or cells entering the square would make small steps
                double near = 1 - squared / BLOCK_REACH;
                double weight = Math.exp(-squared / softness) * near * near;
                sum += weight * value(h);
                total += weight;
            }
        }
        return detail.fade(sum / total, 0.5, size);
    }

    /** A number from 0 to 1 that belongs to place (i, j) of a lattice, the same however often it is asked. */
    public double chance(int layer, long i, long j) {
        return value(corner(seeds[layer], i, j));
    }

    // ---- Fading -----------------------------------------------------------

    private double raw(int layer, double size, double x, double z) {
        return HashNoise.at(seeds[layer], x / size, z / size);
    }

    // ---- Hashing ----------------------------------------------------------

    private static long corner(long seed, long i, long j) {
        long h = seed ^ (i * 0x9E3779B97F4A7C15L) ^ (j * 0xC2B2AE3D27D4EB4FL);
        h = (h ^ (h >>> 32)) * 0xD6E8FEB86659FD93L;
        return (h ^ (h >>> 32)) * 0xD6E8FEB86659FD93L;
    }

    /** Where in its square a cell's middle lies, kept off the sides so that no cell gets very thin. */
    private static double jitterX(long hash) { return 0.1 + 0.8 * ((hash >>> 40) * 0x1p-24); }

    private static double jitterZ(long hash) { return 0.1 + 0.8 * (((hash >>> 16) & 0xFFFFFF) * 0x1p-24); }

    private static double value(long hash) { return (mix(hash) >>> 11) * 0x1p-53; }

    private static long mix(long h) {
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }
}
