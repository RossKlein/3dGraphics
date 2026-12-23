package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.region.Regions;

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

    private final List<SurfaceLayer> layers;

    /** @param layers run on every point in this order */
    public Surface(List<SurfaceLayer> layers) {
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
     * @param colours soil colour as {@code rock << 24 | blue << 16 | green << 8 | red}, which OpenGL reads as RGBA bytes.
     *                The terrain shader paints rock over the soil: where rock is 255 on all but nearly level ground, and
     *                where it is 0 only on very steep ground
     */
    public void fill(double x, double z, double spacing, int size, Regions regions, float[] heights, int[] colours) {
        fill(x, z, spacing, size, regions, heights, colours, null);
    }

    /**
     * As above, and also says how damp the climate is at each point.
     *
     * @param damp 0 to 255 read as unsigned, or null if not wanted
     */
    public void fill(double x, double z, double spacing, int size, Regions regions, float[] heights, int[] colours,
                     byte[] damp) {
        double far = (size - 1) * spacing;
        SurfacePoint point = point(spacing, regions, x, z, x + far, z + far);
        SurfaceLayer[] steps = layers.toArray(SurfaceLayer[]::new);

        for (int j = 0; j < size; j++) {
            double wz = z + j * spacing;
            for (int i = 0; i < size; i++) {
                work(point, steps, x + i * spacing, wz);

                int index = j * size + i;
                heights[index] = (float) point.height;
                colours[index] = rgba(point.soil, Math.max(point.rock, point.mountainRock));
                if (damp != null) damp[index] = (byte) Math.round(point.damp * 255);
            }
        }
    }

    /**
     * A way to ask about single points of a rectangle of world positions, always at the detail of 1 m.
     *
     * @param regions must have every region within {@link #MARGIN} of the rectangle
     */
    public SurfaceProbe probe(Regions regions, double minX, double minZ, double maxX, double maxZ) {
        SurfacePoint point = point(1, regions, minX, minZ, maxX, maxZ);
        point.probing = true;
        return new SurfaceProbe(point, layers.toArray(SurfaceLayer[]::new));
    }

    private static SurfacePoint point(double spacing, Regions regions, double minX, double minZ,
                                      double maxX, double maxZ) {
        SurfacePoint point = new SurfacePoint(new Detail(spacing));
        point.region = new RegionPatch(regions, minX, minZ, maxX, maxZ);
        return point;
    }

    /** Runs every layer on one point. */
    static void work(SurfacePoint point, SurfaceLayer[] steps, double x, double z) {
        point.moveTo(x, z);
        for (SurfaceLayer layer : steps) layer.apply(point);
    }

    private static int rgba(int rgb, double rock) {
        int alpha = (int) Math.round(rock * 255);
        return alpha << 24 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | rgb >> 16;
    }
}
