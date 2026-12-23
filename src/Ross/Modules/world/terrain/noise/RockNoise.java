package Ross.Modules.world.terrain.noise;

import static Ross.Modules.world.terrain.noise.Curves.clamp;

/**
 * Noise with sharp edges: ordinary noise looks soft and rounded, which rock is not. Besides smooth noise it has
 * creases, which have hard crests, and cells, which have flat faces and hard borders.
 *
 * <p>Every use has its own layer number, listed below, so that no two move together. Holds no other state.
 *
 * <p>Every method takes the {@link Detail} of the points asked for, and fades what they cannot show to its average.
 */
public final class RockNoise {

    // ---- Layers -----------------------------------------------------------
    // Creases take one number per octave, hence the gaps. Renumbering changes every world.

    // Cliff outline and height
    public static final int WARP_X = 0, WARP_Z = 1, FINE_WARP_X = 2, FINE_WARP_Z = 3;
    public static final int CLIFF_HEIGHT = 4, CLIFF_HEIGHT_DETAIL = 5;
    public static final int CHARACTER_A = 6, CHARACTER_A_DETAIL = 7, CHARACTER_B = 8, CHARACTER_B_DETAIL = 9;
    public static final int HEADLAND_CELLS = 10, BUTTRESS_CELLS = 11, FACET_CELLS = 12;
    public static final int RIBS = 13, GULLIES = 16;

    // Cliff face, rim and foot
    public static final int LEDGE_WIDTH = 18;
    public static final int SPIKES = 19, NOTCHES = 22;
    public static final int BLOCK_CELLS = 24;
    public static final int RIM_EDGE = 25, RIM_PATCHES = 26, RIM_GRAIN = 28;
    public static final int FALLEN_DENSITY = 30, BOULDER_CELLS = 31, STONE_CELLS = 32, BOULDER_SHAPE = 33, STONE_SHAPE = 34;

    // Inland
    public static final int ROLL = 35, ROLL_DETAIL = 36;
    public static final int MOUNTAIN_WARP_X = 37, MOUNTAIN_WARP_X_DETAIL = 38;
    public static final int MOUNTAIN_WARP_Z = 39, MOUNTAIN_WARP_Z_DETAIL = 40;
    public static final int RIDGES = 41, SPURS = 44;
    public static final int TERRACE_CELLS = 47, TERRACE_PATCHES = 48;

    // Sea floor and soil
    public static final int REEF = 49, SOIL_X = 50, SOIL_Z = 51;

    private static final int LAYERS = 52;

    /** The measured average of one octave of {@link #crease}. */
    private static final double CREASE_AVERAGE = 0.43;

    /** What {@link #cells} found. Also its scratch space, so each thread needs its own. */
    public static final class Cell {
        /** Metres to the middle of the nearest cell. */
        public double nearest;
        /** 0 to 1, the same all over one cell. */
        public double value;
        /** Metres to the border of the cell. */
        public double edge;

        private final double[] middleX = new double[25];
        private final double[] middleZ = new double[25];
        private final double[] squared = new double[25];
    }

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

    /** 0 to 1, with a sharp crest at 1. Each octave is finer and shows mostly on the crests of the one before. */
    public double crease(int layer, double size, int octaves, double x, double z, Detail detail) {
        double sum = 0, total = 0, amplitude = 1, crest = 1;
        for (int octave = 0; octave < octaves; octave++) {
            double v = CREASE_AVERAGE;
            if (detail.shown(size) > 0) {
                // Not the faded noise: noise faded to 0 would come out here as a crest
                double fold = Math.abs(raw(layer + octave, size, x, z)) * 1.25;
                double round = detail.crestRounding(size);
                if (fold < round) fold = (fold * fold / round + round) / 2;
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

    /** The irregular cell of about {@code size} metres that a point lies in. */
    public void cells(int layer, double size, double x, double z, Detail detail, Cell out) {
        if (detail.shown(size) == 0) {
            // Typical distances, so that what is measured from them neither vanishes nor covers everything
            out.nearest = size / 4;
            out.value = 0.5;
            out.edge = size / 4;
            return;
        }

        long seed = seeds[layer];
        double u = x / size, v = z / size;
        long i = (long) Math.floor(u), j = (long) Math.floor(v);

        // The nearest middle is among the 3x3 around, but the border may be shared with one of the 5x5
        int best = 0;
        long bestHash = 0;
        double bestSquared = Double.MAX_VALUE;
        for (int b = -2, k = 0; b <= 2; b++) {
            for (int a = -2; a <= 2; a++, k++) {
                long h = corner(seed, i + a, j + b);
                double px = i + a + jitterX(h), pz = j + b + jitterZ(h);
                double squared = (px - u) * (px - u) + (pz - v) * (pz - v);
                out.middleX[k] = px;
                out.middleZ[k] = pz;
                out.squared[k] = squared;
                if (a >= -1 && a <= 1 && b >= -1 && b <= 1 && squared < bestSquared) {
                    bestSquared = squared;
                    bestHash = h;
                    best = k;
                }
            }
        }

        double border = 9;
        int neighbour = best;
        for (int k = 0; k < 25; k++) {
            if (k == best) continue;
            double dx = out.middleX[k] - out.middleX[best], dz = out.middleZ[k] - out.middleZ[best];
            // Distance to the line halfway between the two middles
            double distance = (out.squared[k] - bestSquared) / (2 * Math.sqrt(dx * dx + dz * dz));
            if (distance < border) {
                border = distance;
                neighbour = k;
            }
        }

        out.nearest = Math.sqrt(bestSquared) * size;
        out.edge = border * size;

        double value = value(bestHash);
        if (detail.borderBlend() > 0) {
            long other = corner(seed, i + neighbour % 5 - 2, j + neighbour / 5 - 2);
            value = blend(value, value(other), out.edge, detail);
        }
        out.value = detail.fade(value, 0.5, size);
    }

    /**
     * As {@link #cells} but much cheaper, for when the border does not matter: {@link Cell#edge} is not set. The value
     * is the cell's own, neither blended nor faded, so that it can tell cells apart.
     */
    public void nearestCell(int layer, double size, double x, double z, Detail detail, Cell out) {
        if (detail.shown(size) == 0) {
            out.nearest = size / 4;
            out.value = 0.5;
            return;
        }

        long seed = seeds[layer];
        double u = x / size, v = z / size;
        long i = (long) Math.floor(u), j = (long) Math.floor(v);

        long bestHash = 0;
        double bestSquared = Double.MAX_VALUE;
        for (int b = -1; b <= 1; b++) {
            for (int a = -1; a <= 1; a++) {
                long h = corner(seed, i + a, j + b);
                double px = i + a + jitterX(h), pz = j + b + jitterZ(h);
                double squared = (px - u) * (px - u) + (pz - v) * (pz - v);
                if (squared < bestSquared) {
                    bestSquared = squared;
                    bestHash = h;
                }
            }
        }

        out.nearest = Math.sqrt(bestSquared) * size;
        out.value = value(bestHash);
    }

    /** {@link Cell#value} of {@link #cells} at about the cost of {@link #nearestCell}. */
    public double blendedCellValue(int layer, double size, double x, double z, Detail detail) {
        if (detail.shown(size) == 0) return 0.5;

        long seed = seeds[layer];
        double u = x / size, v = z / size;
        long i = (long) Math.floor(u), j = (long) Math.floor(v);

        long bestHash = 0, nextHash = 0;
        double bestSquared = Double.MAX_VALUE, nextSquared = Double.MAX_VALUE;
        double bestX = 0, bestZ = 0, nextX = 0, nextZ = 0;
        for (int b = -1; b <= 1; b++) {
            for (int a = -1; a <= 1; a++) {
                long h = corner(seed, i + a, j + b);
                double px = i + a + jitterX(h), pz = j + b + jitterZ(h);
                double squared = (px - u) * (px - u) + (pz - v) * (pz - v);
                if (squared < bestSquared) {
                    nextSquared = bestSquared;
                    nextHash = bestHash;
                    nextX = bestX;
                    nextZ = bestZ;
                    bestSquared = squared;
                    bestHash = h;
                    bestX = px;
                    bestZ = pz;
                } else if (squared < nextSquared) {
                    nextSquared = squared;
                    nextHash = h;
                    nextX = px;
                    nextZ = pz;
                }
            }
        }

        double value = value(bestHash);
        if (detail.borderBlend() > 0) {
            double dx = nextX - bestX, dz = nextZ - bestZ;
            double edge = (nextSquared - bestSquared) / (2 * Math.sqrt(dx * dx + dz * dz)) * size;
            value = blend(value, value(nextHash), edge, detail);
        }
        return detail.fade(value, 0.5, size);
    }

    /** The fraction of a number, to draw a second value out of a cell's. */
    public static double fraction(double v) {
        return clamp(v - Math.floor(v), 0, 1);
    }

    // ---- Fading -----------------------------------------------------------

    private double raw(int layer, double size, double x, double z) {
        return HashNoise.at(seeds[layer], x / size, z / size);
    }

    /** A cell's value {@code edge} metres from its border: halfway to the neighbour's on the border itself. */
    private static double blend(double own, double neighbour, double edge, Detail detail) {
        return own + (neighbour - own) * 0.5 * (1 - Math.min(1, edge / detail.borderBlend()));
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
