package Ross.Modules.world.terrain.far;

import Ross.Modules.made.Recipe;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.surface.GroundType;
import Ross.Modules.world.terrain.surface.StoneMap;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The land of one region as it looks from far off: a point every {@link #SPACING} metres, on the points of the coarsest ring of the ground, so
 * that both have the very same heights. Arrays are indexed {@code row * SIDE + column}.
 *
 * @param heights tenths of a metre above the sea, of the water where there is a river or lake
 * @param colours {@code rock << 24 | blue << 16 | green << 8 | red}, which OpenGL reads as RGBA bytes: the colour of the soil, or of the
 *                forest on it, and how bare the rock is
 * @param looks   {@code forest << 16 | white << 8 | damp}, of 255 each: how closed the leaves are over it, how white and not red its rock is,
 *                and how damp the climate is
 */
public record FarPiece(short[] heights, int[] colours, int[] looks) {

    public static final int SPACING = 32;

    /** Points along a side. */
    public static final int SIDE = RegionCoord.CELLS * RegionCoord.CELL_SIZE / SPACING;

    /**
     * Points along each edge that are not worked out, as that would need the regions beside this one, each of which takes most of a second.
     * {@link FarLand} bridges them.
     */
    static final int EDGE = 2;

    static final int HEIGHT_STEPS = 10;

    /** What a river or lake looks like from above, and how many metres of water there are where it hides its bed. */
    private static final int   RIVER = 0x33504A;
    private static final float DEEP  = .25f;

    /** How one is made and kept. */
    public record Made(TerrainPipeline pipeline, long seed, RegionCoord where) implements Recipe<FarPiece> {

        @Override public String folder() { return "far"; }

        @Override public String id() { return where.x() + "_" + where.z(); }

        /** To be raised whenever the land or the colours of the ground change. */
        @Override public int version() { return 2; }

        @Override public Object settings() { return List.of(seed, where, SPACING); }

        @Override
        public FarPiece make(BooleanSupplier cancelled) {
            Region region = pipeline.region(where, cancelled);
            if (region == null) return null;
            int     inner  = SIDE - 2 * EDGE;
            float[] height = new float[inner * inner], water = new float[4 * inner * inner];
            int[]   ground = new int[inner * inner];
            byte[]  damp   = new byte[inner * inner], lush = new byte[inner * inner];
            double  x = where.firstCellX() * (double) RegionCoord.CELL_SIZE + EDGE * SPACING;
            double  z = where.firstCellZ() * (double) RegionCoord.CELL_SIZE + EDGE * SPACING;
            pipeline.surface.fill(x, z, SPACING, inner, coord -> coord.equals(where) ? region : null, height, ground, damp, null, lush, water, null);

            FarPiece out = new FarPiece(new short[SIDE * SIDE], new int[SIDE * SIDE], new int[SIDE * SIDE]);
            for (int j = 0; j < inner; j++) {
                for (int i = 0; i < inner; i++) {
                    int     from = j * inner + i, to = (j + EDGE) * SIDE + i + EDGE;
                    boolean wet  = water[4 * from] > DEEP;
                    float   up   = height[from] + (wet ? water[4 * from] : 0);
                    out.heights[to] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(up * HEIGHT_STEPS)));

                    GroundType type   = GroundType.at(ground[from] & 0xFF);
                    int colour = wet ? RIVER : type.fromAbove((damp[from] & 0xFF) / 255.0, (lush[from] & 0xFF) / 255.0);
                    int rock   = wet ? 0 : ground[from] >>> 24;
                    out.colours[to] = rock << 24 | (colour & 0xFF) << 16 | colour & 0xFF00 | colour >> 16 & 0xFF;

                    int white  = StoneMap.white(ground[from] >> 8 & 0xFF) * 255 / StoneMap.WHITEST;
                    int forest = wet ? 0 : Math.round(type.leafy() * 255);
                    out.looks[to] = forest << 16 | white << 8 | damp[from] & 0xFF;
                }
            }
            return out;
        }

        @Override public int bytes(FarPiece made) { return SIDE * SIDE * (Short.BYTES + 2 * Integer.BYTES); }

        @Override
        public void write(FarPiece made, ByteBuffer out) {
            for (short height : made.heights) out.putShort(height);
            for (int colour : made.colours) out.putInt(colour);
            for (int look : made.looks) out.putInt(look);
        }

        @Override
        public FarPiece read(ByteBuffer in) {
            FarPiece kept = new FarPiece(new short[SIDE * SIDE], new int[SIDE * SIDE], new int[SIDE * SIDE]);
            for (int i = 0; i < kept.heights.length; i++) kept.heights[i] = in.getShort();
            for (int i = 0; i < kept.colours.length; i++) kept.colours[i] = in.getInt();
            for (int i = 0; i < kept.looks.length; i++) kept.looks[i] = in.getInt();
            return kept;
        }
    }
}
