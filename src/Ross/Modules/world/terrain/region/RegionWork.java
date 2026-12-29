package Ross.Modules.world.terrain.region;

/**
 * The scratch area one region is computed in: the region plus {@link #PADDING} cells on every side, because the rules
 * look at land and water around a cell. Passes fill the arrays one after another. Near the edge of the area values are
 * wrong, since what they depend on lies outside; the padding is wide enough that none of that reaches the region.
 *
 * <p>Arrays are indexed by {@link #index}. A field that does not apply to a cell, such as depth on land, stays zero.
 */
public final class RegionWork {

    /** Furthest a coastline is looked for, in metres. Shore distances stop here. */
    static final float MAX_SHORE = 2600f;

    /** 3,600 m: shore distance, shelf smoothing, cliff growth and nearby water, each depending on the next. */
    static final int PADDING = 225;

    static final int SIZE = RegionCoord.CELLS + 2 * PADDING;

    /** World cell index of column 0 and of row 0. */
    final int originX, originZ;

    // ---- CoastPass --------------------------------------------------------
    final boolean[] land     = new boolean[SIZE * SIZE];
    /** Metres to the nearest cell of the other kind, land or water; at most {@link #MAX_SHORE}. */
    final float[]   shore    = new float[SIZE * SIZE];
    /** On water, the index of the nearest land cell, or {@link GridDistance#NONE}. Unspecified on land. */
    int[]           nearestLand;
    /** 0 to 1: how much of the 620 m square around the cell is water. */
    final float[]   water    = new float[SIZE * SIZE];
    final float[]   humidity = new float[SIZE * SIZE];
    /** Land near the sea, where beaches and coastal cliffs form. */
    final boolean[] coastal  = new boolean[SIZE * SIZE];
    /** Coastal land open enough to be green behind its beach. */
    final boolean[] canBeGreen = new boolean[SIZE * SIZE];
    /** {@link #canBeGreen} and further from the water than the beach is wide. */
    final boolean[] green    = new boolean[SIZE * SIZE];

    // ---- SwellPass --------------------------------------------------------
    /** Metres to the land that waves run towards: positive on it, negative everywhere else. */
    final float[]   swell    = new float[SIZE * SIZE];
    /** 0 to 1: how much open water they come over. */
    final float[]   open     = new float[SIZE * SIZE];

    // ---- CliffPass --------------------------------------------------------
    /** Cliff strength, 0 to 1. Until BiomePass this is without the mountains. */
    final float[]   cliff    = new float[SIZE * SIZE];
    /**
     * How strongly a coastal cliff stands around here, 0 to 1. Unlike {@link #cliff} it continues under the beach
     * and a little way under the water, because the exact cliff line is drawn later at a finer spacing.
     */
    final float[]   coastCliff = new float[SIZE * SIZE];
    /** 0 to 1: whether land leads from here, not too far, to where mountains stand. Carried on over the water as {@link #coastCliff}. */
    final float[]   backed   = new float[SIZE * SIZE];
    /** The {@link Region} flags. */
    final byte[]    flags    = new byte[SIZE * SIZE];

    // ---- RoughPass --------------------------------------------------------
    /** 0 to 1: how much rougher high land makes the sea around here. Inside the region only. */
    final float[]   rough    = new float[SIZE * SIZE];

    // ---- BiomePass --------------------------------------------------------
    /** {@link Biome} ordinals. In the padding only coastal cells have one, which the shelf width depends on. */
    final byte[]    biome    = new byte[SIZE * SIZE];
    /** This and the fields below are filled inside the region only: nothing looks at a neighbour's. */
    final float[]   wetness  = new float[SIZE * SIZE];
    final float[]   height   = new float[SIZE * SIZE];

    // ---- DepthPass --------------------------------------------------------
    final float[]   depth    = new float[SIZE * SIZE];

    /** @param firstCellX world cell index of the region's first column, not of the padding */
    RegionWork(int firstCellX, int firstCellZ) {
        originX = Math.subtractExact(firstCellX, PADDING);
        originZ = Math.subtractExact(firstCellZ, PADDING);
    }

    int index(int x, int z) { return z * SIZE + x; }

    /** Whether a cell belongs to the region, not the padding. */
    static boolean inRegion(int x, int z) {
        return x >= PADDING && x < SIZE - PADDING && z >= PADDING && z < SIZE - PADDING;
    }

    /** World position in metres of a column. Exact, so every work area gets the same noise for a cell. */
    double worldX(int x) { return ((long) originX + x) * (double) RegionCoord.CELL_SIZE; }

    /** World position in metres of a row. */
    double worldZ(int z) { return ((long) originZ + z) * (double) RegionCoord.CELL_SIZE; }
}
