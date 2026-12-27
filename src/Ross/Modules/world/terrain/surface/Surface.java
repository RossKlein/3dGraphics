package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.region.Waters;

import java.util.List;

/**
 * The exact ground of a world: height and colour at any point, worked out from the regions around it. Any number of
 * threads may use one at once.
 *
 * <p>A point's height does not depend on the area it is asked with, so neighbouring tiles of one level always meet.
 * It does depend on the spacing: levels differ in how much {@link Detail} they have.
 */
public final class Surface {

    /** How far beyond the points asked for the surface looks, in metres. Regions must be present that far out. */
    public static final double MARGIN = 64;

    /** How far above the ground water is where there is none: well below it. */
    public static final float NO_WATER = -8;

    /** Steps per metre of the distance to the coastline, and the most metres that are told on land. */
    public static final float SHORE_STEPS = 10, SHORE_MOST = 255;

    /** Metres from the coastline on land and in water up to which land does something to the waves. */
    public static final float SWELL_IN = 150, SWELL_OUT = 1500;

    private final StoneMap stones;
    private final List<SurfaceLayer> layers;

    /**
     * @param stones which stone the rock is of
     * @param layers run on every point in this order
     */
    public Surface(StoneMap stones, List<SurfaceLayer> layers) {
        this.stones = stones;
        this.layers = List.copyOf(layers);
    }

    /**
     * Fills a square grid of points; the one at column i and row j goes to index {@code j * size + i}.
     *
     * @param x       world position of column 0 in metres
     * @param z       world position of row 0 in metres
     * @param spacing metres between points
     * @param regions must have every region within {@link #MARGIN} of the area being filled
     * @param heights metres above sea level; the sea floor is negative
     * @param colours {@code rock << 24 | seaward << 16 | stone << 8 | type}, which OpenGL reads as RGBA bytes: type is
     *                the ordinal of the {@link GroundType}, stone as in {@link StoneMap}, and seaward the
     *                direction of the water in 256ths of a turn from x to z. The terrain shader paints rock over the
     *                soil: where rock is 255 on all but nearly level ground, and where it is 0 only on very steep ground
     */
    public void fill(double x, double z, double spacing, int size, Regions regions, float[] heights, int[] colours) {
        fill(x, z, spacing, size, regions, heights, colours, null, null, null, null, null);
    }

    /**
     * As above, and also says how damp the climate is at each point and how far it is from the water.
     *
     * @param damp  0 to 255 read as unsigned, or null if not wanted
     * @param shore how far it is to the coastline in {@link #SHORE_STEPS}, at most {@link #SHORE_MOST} metres on land and negative in water, or
     *              null if not wanted
     * @param lush  how well things grow, 0 to 255 read as unsigned, or null if not wanted
     * @param water four numbers a point, or null if not wanted: metres that the water of a stream or pond stands above
     *              the ground, which is less than none beside it, metres a second that it flows in x and z, and 0 to 1 how much of it is left where it
     *              runs out into the sea; in and beside the pool of a spring that is from 1 at the edge to 2 in the middle
     * @param swell three numbers a point, or null if not wanted: metres to the land that waves run towards, negative before it, 0 to 1 how much
     *              open water they come over, and 0 to 1 how much rougher high land makes the sea
     * @return whether there is any such water
     */
    public boolean fill(double x, double z, double spacing, int size, Regions regions, float[] heights, int[] colours,
                        byte[] damp, short[] shore, byte[] lush, float[] water, float[] swell) {
        boolean wet = false;
        double far = (size - 1) * spacing;
        SurfacePoint point = point(spacing, regions, x, z, x + far, z + far);
        SurfaceLayer[] steps = layers.toArray(SurfaceLayer[]::new);

        for (int j = 0; j < size; j++) {
            double wz = z + j * spacing;
            for (int i = 0; i < size; i++) {
                work(point, steps, x + i * spacing, wz);

                int index = j * size + i;
                heights[index] = (float) point.height;
                colours[index] = texel(point.type, stones.at(point), point.region.seaward(),
                        Math.max(point.rock, point.mountainRock));
                if (damp != null) damp[index] = (byte) Math.round(point.damp * 255);
                if (shore != null) shore[index] = (short) Math.round(SHORE_STEPS * Math.min(SHORE_MOST, point.shore));
                if (lush != null) lush[index] = (byte) Math.round(point.lush * 255);
                if (swell != null) {
                    swell[3 * index]     = (float) point.region.swell();
                    swell[3 * index + 1] = (float) point.region.open();
                    swell[3 * index + 2] = (float) point.region.rough();
                }
                if (water != null) {
                    boolean near = point.water.edge != Double.POSITIVE_INFINITY;
                    wet |= near;
                    water[4 * index]     = near ? (float) Math.max(NO_WATER, point.water.level - point.height) : NO_WATER;
                    water[4 * index + 1] = near ? (float) point.water.flowX : 0;
                    water[4 * index + 2] = near ? (float) point.water.flowZ : 0;
                    water[4 * index + 3] = near ? look(point.water) : 0;
                }
            }
        }
        return wet;    }

    /**
     * A way to ask about single points of a rectangle of world positions, always at the detail of 1 m.
     *
     * @param regions must have every region within {@link #MARGIN} of the rectangle
     */
    public SurfaceProbe probe(Regions regions, double minX, double minZ, double maxX, double maxZ) {
        SurfacePoint point = point(1, regions, minX, minZ, maxX, maxZ);
        return new SurfaceProbe(point, stones, layers.toArray(SurfaceLayer[]::new));
    }

    private static SurfacePoint point(double spacing, Regions regions, double minX, double minZ,
                                      double maxX, double maxZ) {
        SurfacePoint point = new SurfacePoint(new Detail(spacing));
        point.region = new RegionPatch(regions, minX, minZ, maxX, maxZ);
        return point;
    }

    /** A little above 1 just beside a spring. */
    private static float look(Waters.At water) {
        return (float) (water.spring > 0 ? 1.03 + .97 * water.spring : water.welling > .5 && water.edge < 7 ? 1.03 : water.held);
    }

    /** Runs every layer on one point. */
    static void work(SurfacePoint point, SurfaceLayer[] steps, double x, double z) {
        point.moveTo(x, z);
        for (SurfaceLayer layer : steps) layer.apply(point);
    }

    private static int texel(GroundType type, int stone, int seaward, double rock) {
        return (int) Math.round(rock * 255) << 24 | seaward << 16 | stone << 8 | type.ordinal();
    }
}
