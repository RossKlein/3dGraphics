package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.Waters;

/** The point the {@link SurfaceLayer}s are working on: where it is, and the ground there so far. One thread only. */
public final class SurfacePoint {

    // ---- Where it is ------------------------------------------------------

    /** World position in metres. */
    double x, z;
    /** Metres to the coastline: positive on land, negative in water. */
    double shore;
    /** What the regions say, already moved to this point. */
    RegionPatch region;
    /** How fine the ground can be at the spacing of these points. */
    final Detail detail;

    // ---- The ground so far ------------------------------------------------

    /** Metres above sea level; the sea floor is negative. */
    double height;
    /** The kind of ground, and its mean colour as 0xRRGGBB. */
    GroundType type;
    int soil;
    /** 0 to 1: how bare the rock is. */
    double rock;
    /** Whether the point lies in front of a cliff line, where beach goes whatever grows behind it. */
    boolean beforeCliff;
    /** 0 to 1: how much of a mountain this is. */
    double mountain;
    /** Metres of the tableland that a mountain is cut down to at the coast. {@link CliffLayer} raises the ground by it. */
    double table;
    /** 0 to 1: how bare the rock of a mountain is. Kept apart from {@link #rock}, which is that of coastal cliffs. */
    double mountainRock;
    /** The perch of the last cell that {@link MountainFeatures} looked at. */
    final MountainFeatures.Perch perch = new MountainFeatures.Perch();
    /** 0 to 1: how damp the climate is, which decides what stone the rock is. */
    double damp;

    /** 0 to 1: how near a river or lake of fresh water is. */
    double fresh;
    /** 0 to 1: how well things grow here, see {@link LushLayer}. */
    double lush;

    /** The stream or pond around, whose edge is infinitely far if there is none. */
    final Waters.At water = new Waters.At();
    /** The same of rivers and lakes alone, and the delta around. */
    final Waters.At river = new Waters.At();
    final Waters.Fan fan = new Waters.Fan();
    /** The channel of a delta around. */
    final Waters.At arm = new Waters.At();

    // ---- Scratch space of single layers -----------------------------------

    final CliffLayer.Shape cliff = new CliffLayer.Shape();
    /** The square of MountainLayer's grid that the corners kept here belong to. */
    long mountainColumn = Long.MIN_VALUE, mountainRow;
    final double[] mountainCorners = new double[16];
    /** Made when the first mountain is met. */
    MountainFacets facets;

    SurfacePoint(Detail detail) {
        this.detail = detail;
    }

    /** Moves on to another point and forgets the ground of the last one. */
    void moveTo(double x, double z) {
        this.x = x;
        this.z = z;
        region.moveTo(x, z);
        shore = region.shore();
        height = 0;
        type = null;
        soil = 0;
        rock = 0;
        beforeCliff = false;
        mountain = 0;
        table = 0;
        mountainRock = 0;
        damp = 0;
        fresh = 0;
        lush = 1;
        water.edge = river.edge = Double.POSITIVE_INFINITY;
    }
}
