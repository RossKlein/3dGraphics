package Ross.Modules.world.terrain.region;

/**
 * What the terrain is over one square of {@link RegionCoord#CELLS} cells a side: the input to detail tiles, and coarse
 * enough to draw distant ground from directly. Immutable, so any thread may read it.
 *
 * <p>Cells are addressed by column and row within the region. Biomes are categories: never average them.
 */
public final class Region {

    /** The coastal cliff meets the water. */
    public static final int SEA_CLIFF = 1;
    /** The coastal cliff stands behind the beach. */
    public static final int BEACH_CLIFF = 2;
    /** Cliff strength here shapes mountains and inland cliffs. */
    public static final int INLAND_CLIFF = 4;
    /** Coral grows here, and has built the sea floor up, as {@link #depth} shows. */
    public static final int CORAL = 8;
    /** The beach is of gravel, or the sea floor before one; and the foot of some coastal cliffs. */
    public static final int SHINGLE = 16;

    /** Steps per metre of the stored heights and depths. */
    private static final float HEIGHT_STEPS = 64f;
    /** Steps per metre of the stored shore distance. */
    private static final float SHORE_STEPS = 8f;

    private static final int N = RegionCoord.CELLS;

    /** World cell index of column 0 and of row 0. */
    public final int firstCellX, firstCellZ;

    private final byte[]  biome    = new byte[N * N];
    private final byte[]  flags    = new byte[N * N];
    private final byte[]  cliff    = new byte[N * N];
    private final byte[]  coastCliff = new byte[N * N];
    private final byte[]  backed   = new byte[N * N];
    private final byte[]  humidity = new byte[N * N];
    private final byte[]  wetness  = new byte[N * N];
    private final short[] height   = new short[N * N];
    private final short[] depth    = new short[N * N];
    private final short[] shore    = new short[N * N];
    private final short[] swell    = new short[N * N];
    private final byte[]  open     = new byte[N * N];
    private final byte[]  rough    = new byte[N * N];

    private Waters waters = Waters.NONE, rivers = Waters.NONE;

    /** Copies the middle of a finished work area. */
    Region(RegionWork work) {
        firstCellX = work.originX + RegionWork.PADDING;
        firstCellZ = work.originZ + RegionWork.PADDING;
        for (int z = 0; z < N; z++) {
            for (int x = 0; x < N; x++) {
                int to   = z * N + x;
                int from = work.index(x + RegionWork.PADDING, z + RegionWork.PADDING);
                biome[to]    = work.biome[from];
                flags[to]    = work.flags[from];
                cliff[to]    = toByte(work.cliff[from]);
                coastCliff[to] = toByte(work.coastCliff[from]);
                backed[to]   = toByte(work.backed[from]);
                humidity[to] = toByte(work.humidity[from]);
                wetness[to]  = toByte(work.wetness[from]);
                height[to]   = (short) Math.round(work.height[from] * HEIGHT_STEPS);
                depth[to]    = (short) Math.round(work.depth[from] * HEIGHT_STEPS);
                shore[to]    = (short) Math.round((work.land[from] ? work.shore[from] : -work.shore[from]) * SHORE_STEPS);
                swell[to]    = (short) Math.round(work.swell[from] * SHORE_STEPS);
                open[to]     = toByte(work.open[from]);
                rough[to]    = toByte(work.rough[from]);
            }
        }
    }

    /** Gives it its streams and ponds, which follow from the rest. Only for whoever makes it, before anyone else has it. */
    public Region with(Waters found) {
        waters = found;
        return this;
    }

    public Waters waters() { return waters; }

    /** As {@link #with}, its rivers, lakes and deltas, which have to be there before its streams are looked for. */
    public Region withRivers(Waters found) {
        rivers = found;
        return this;
    }

    public Waters rivers() { return rivers; }

    public Biome biome(int x, int z) { return Biome.of(biome[index(x, z)]); }

    /** Any of {@link #SEA_CLIFF}, {@link #BEACH_CLIFF}, {@link #INLAND_CLIFF}, {@link #CORAL} and {@link #SHINGLE}. */
    public int flags(int x, int z) { return flags[index(x, z)]; }

    /** 0 to 1. */
    public float cliffStrength(int x, int z) { return fromByte(cliff[index(x, z)]); }

    /**
     * How strongly a coastal cliff stands around here, 0 to 1. Unlike {@link #cliffStrength} it continues under the
     * beach and a little way under the water, so that the cliff line can be drawn at a finer spacing.
     */
    public float coastCliff(int x, int z) { return fromByte(coastCliff[index(x, z)]); }

    /**
     * 0 to 1: whether land leads from here, not too far, to where mountains stand, as it does not on small islands and
     * spits. Continues a little way over the water.
     */
    public float backed(int x, int z) { return fromByte(backed[index(x, z)]); }

    /** 0 to 1. */
    public float humidity(int x, int z) { return fromByte(humidity[index(x, z)]); }

    /** Humidity including the effect of being inland; 0 to 1. Zero in water. */
    public float wetness(int x, int z) { return fromByte(wetness[index(x, z)]); }

    /** Rough height in metres above sea level; zero in water. Not the final surface. */
    public float height(int x, int z) { return (height[index(x, z)] & 0xFFFF) / HEIGHT_STEPS; }

    /** Water depth in metres, coral included; zero on land. */
    public float depth(int x, int z) { return (depth[index(x, z)] & 0xFFFF) / HEIGHT_STEPS; }

    /** Metres to the coastline: positive on land, negative in water, at most {@link RegionWork#MAX_SHORE} either way. */
    public float shoreDistance(int x, int z) { return shore[index(x, z)] / SHORE_STEPS; }

    /** As {@link #shoreDistance}, to the land that waves run towards, which small islands near larger land are not. */
    public float swellDistance(int x, int z) { return swell[index(x, z)] / SHORE_STEPS; }

    /** 0 to 1: how much open water the waves come over that arrive here. */
    public float open(int x, int z) { return fromByte(open[index(x, z)]); }

    /** 0 to 1: how much rougher the high land around makes the sea here. */
    public float rough(int x, int z) { return fromByte(rough[index(x, z)]); }

    private static int index(int x, int z) { return z * N + x; }

    private static byte toByte(float v) { return (byte) Math.round(Math.max(0f, Math.min(1f, v)) * 255f); }

    private static float fromByte(byte b) { return (b & 0xFF) / 255f; }
}
