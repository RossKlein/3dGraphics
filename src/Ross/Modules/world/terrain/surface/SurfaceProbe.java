package Ross.Modules.world.terrain.surface;

/**
 * Asks the exact ground about single points, for things that stand on it. Always at the finest detail, whatever the
 * distance between the points. Made by {@link Surface#probe}. One thread only.
 */
public final class SurfaceProbe {

    private final SurfacePoint point;
    private final SurfaceLayer[] steps;

    SurfaceProbe(SurfacePoint point, SurfaceLayer[] steps) {
        this.point = point;
        this.steps = steps;
    }

    /** Moves to a point within the area given to {@link Surface#probe}; the other methods then describe it. */
    public void moveTo(double x, double z) { Surface.work(point, steps, x, z); }

    /** Metres above sea level; the sea floor is negative. */
    public double height() { return point.height; }

    /** Metres to the coastline: positive on land, negative in water. */
    public double shore() { return point.shore; }

    /** Soil colour as 0xRRGGBB. */
    public int soil() { return point.soil; }

    /** Whether the soil is loose sand or shingle, on which rock ends in a hard line. */
    public boolean sandy() {
        return point.soil == Palette.SAND || point.soil == Palette.WET_SAND || point.shingle;
    }

    /** 0 to 1: how much of a coastal cliff's face or rim this is. */
    public double coastCliff() { return point.rock; }

    /** 0 to 1: how damp the climate is, which decides what stone the rock is. */
    public double damp() { return point.damp; }

    /** 0 to 1: how much of a mountain this is. */
    public double mountain() { return point.mountain; }
}
