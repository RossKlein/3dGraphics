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
     *                The terrain shader paints rock over the soil: everywhere where rock is 255, and only on very steep
     *                ground where it is 0
     */
    public void fill(double x, double z, double spacing, int size, Regions regions, float[] heights, int[] colours) {
        double far = (size - 1) * spacing;
        SurfacePoint point = new SurfacePoint(new Detail(spacing));
        point.region = new RegionPatch(regions, x, z, x + far, z + far);
        SurfaceLayer[] steps = layers.toArray(SurfaceLayer[]::new);

        for (int j = 0; j < size; j++) {
            double wz = z + j * spacing;
            for (int i = 0; i < size; i++) {
                point.moveTo(x + i * spacing, wz);
                for (SurfaceLayer layer : steps) layer.apply(point);

                int index = j * size + i;
                heights[index] = (float) point.height;
                colours[index] = rgba(point.soil, point.rock);
            }
        }
    }

    private static int rgba(int rgb, double rock) {
        int alpha = (int) Math.round(rock * 255);
        return alpha << 24 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | rgb >> 16;
    }
}
