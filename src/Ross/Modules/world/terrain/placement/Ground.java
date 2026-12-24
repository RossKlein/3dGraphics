package Ross.Modules.world.terrain.placement;

import Ross.Modules.world.terrain.surface.SurfaceProbe;

import java.util.Arrays;

/**
 * The heights under and around one square, on a grid fit for one size of rock. A point of the grid is worked out when
 * it is first asked for, and lies at a whole multiple of the spacing from the world's origin, so that neighbouring
 * squares see the same ground. One thread only.
 */
final class Ground {

    final SurfaceProbe probe;
    private final double  spacing;
    private final long    firstX, firstZ;
    private final int     width;
    private final float[] heights;
    private final byte[]  bare;

    /** @param span metres a side of the area, from {@code minX, minZ}, that heights may be asked for */
    Ground(SurfaceProbe probe, double spacing, double minX, double minZ, double span) {
        this.probe   = probe;
        this.spacing = spacing;
        this.firstX  = (long) Math.floor(minX / spacing);
        this.firstZ  = (long) Math.floor(minZ / spacing);
        this.width   = (int) Math.ceil(span / spacing) + 3;
        this.heights = new float[width * width];
        this.bare    = new byte[width * width];
        Arrays.fill(heights, Float.NaN);
    }

    /** Metres above sea level, blended between the four points of the grid around. */
    double height(double x, double z) {
        double gx = x / spacing, gz = z / spacing;
        long i = (long) Math.floor(gx), j = (long) Math.floor(gz);
        double fx = gx - i, fz = gz - j;
        double near = node(i, j) * (1 - fx) + node(i + 1, j) * fx;
        double far = node(i, j + 1) * (1 - fx) + node(i + 1, j + 1) * fx;
        return near * (1 - fz) + far * fz;
    }

    /** 0 to 1: how much bare rock there is, at the nearest point of the grid. */
    double bare(double x, double z) {
        long i = Math.round(x / spacing), j = Math.round(z / spacing);
        node(i, j);
        return (bare[(int) (j - firstZ) * width + (int) (i - firstX)] & 0xFF) / 255.0;
    }

    private double node(long i, long j) {
        int at = (int) (j - firstZ) * width + (int) (i - firstX);
        float h = heights[at];
        if (h != h) {
            probe.moveTo(i * spacing, j * spacing);
            heights[at] = h = (float) probe.height();
            bare[at] = (byte) Math.round(probe.bare() * 255);
        }
        return h;
    }
}
