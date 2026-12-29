package Ross.Modules.world.terrain.surface;

/**
 * Asks the exact ground about single points, for things that stand on it. Always at the finest detail, whatever the
 * distance between the points. Made by {@link Surface#probe}. One thread only.
 */
public final class SurfaceProbe {

    private final SurfacePoint point;
    private final StoneMap stones;
    private final SurfaceLayer[] steps;

    SurfaceProbe(SurfacePoint point, StoneMap stones, SurfaceLayer[] steps) {
        this.point = point;
        this.stones = stones;
        this.steps = steps;
    }

    /** Moves to a point within the area given to {@link Surface#probe}; the other methods then describe it. */
    public void moveTo(double x, double z) { Surface.work(point, steps, x, z); }

    /** Metres above sea level; the sea floor is negative. */
    public double height() { return point.height; }

    /** Metres to the coastline: positive on land, negative in water. */
    public double shore() { return point.shore; }

    /** Metres to the edge of a stream or pond, negative in it, infinite if none is near. */
    public double water() { return point.water.edge; }

    /** By such water, -1 at the slow inside of a bend to 1 at its fast outside, and half its width in metres; 0 if none is near. */
    public double turn()  { return point.water.edge == Double.POSITIVE_INFINITY ? 0 : point.water.turn; }
    public double broad() { return point.water.edge == Double.POSITIVE_INFINITY ? 0 : point.water.half; }

    /** 0 to 1: how much such water is the pool of a spring. */
    public double welling() { return point.water.edge == Double.POSITIVE_INFINITY ? 0 : point.water.welling; }

    /** A spring in a square of the world, whose sides are to be a whole part of a region's, see {@code Waters.spring}. */
    public boolean spring(double fromX, double fromZ, double side, double[] to) { return point.region.spring(fromX, fromZ, side, to); }

    /** The same as far as {@code most} metres, which it is if there is none, and without its small bends. */
    public double water(double most) { return point.region.waterWithin(point.x, point.z, most); }

    /** The kind of ground, which follows what grows there. */
    public GroundType ground() { return point.type; }

    /** Soil colour as 0xRRGGBB. */
    public int soil() { return point.soil; }

    /** Whether the soil is loose sand or shingle, on which rock ends in a hard line. */
    public boolean sandy() { return point.type.loose; }

    /** 0 to 1: how much of a coastal cliff's face or rim this is. */
    public double coastCliff() { return point.rock; }

    /** 0 to 1: how much of a coastal cliff here is one sheer wall, and how much of it goes up in steps. */
    public double sheer()   { return point.cliff.sheer(); }
    public double stepped() { return point.cliff.stepped(); }

    /** 0 to 1: how much bare rock there is, of a cliff or a mountain. */
    public double bare() { return Math.max(point.rock, point.mountainRock); }

    /** 0 to 1: how damp the climate is, which decides what stone the rock is. */
    public double damp() { return point.damp; }

    /** 0 to 1: how much of the sea floor around is a reef. */
    public double coral() { return point.region.coral(); }

    /** 0 to 1: how much of what is around is a beach of gravel or the sea floor before one. */
    public double shingle() { return point.region.shingle(); }

    /** Which of the world's stones the rock is and how white, see {@link StoneMap}. */
    public int stone() { return stones.at(point); }

    /** 0 to 1: how much of a mountain this is. */
    public double mountain() { return point.mountain; }
}
