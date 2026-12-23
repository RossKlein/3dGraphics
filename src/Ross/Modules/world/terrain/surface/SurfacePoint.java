package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.RockNoise;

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
    /** Whether only single points are asked about, whose colour of rock on mountains nothing reads. */
    boolean probing;

    // ---- The ground so far ------------------------------------------------

    /** Metres above sea level; the sea floor is negative. */
    double height;
    /** Soil colour as 0xRRGGBB. */
    int soil;
    /** 0 to 1: how bare the rock is. */
    double rock;
    /** Whether the point lies in front of a cliff line, where beach goes whatever grows behind it. */
    boolean beforeCliff;
    /** 0 to 1: how much of a mountain this is. */
    double mountain;
    /** 0 to 1: how bare the rock of a mountain is. Kept apart from {@link #rock}, which is that of coastal cliffs. */
    double mountainRock;
    /** 0 to 1: how damp the climate is, which decides what stone the rock is. */
    double damp;
    /** Whether the soil is shingle. */
    boolean shingle;

    // ---- Scratch space of single layers -----------------------------------

    final CliffLayer.Shape cliff = new CliffLayer.Shape();
    /** The square of MountainLayer's grid that the corners kept here belong to. */
    long mountainColumn = Long.MIN_VALUE, mountainRow;
    final double[] mountainCorners = new double[16];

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
        soil = 0;
        rock = 0;
        beforeCliff = false;
        mountain = 0;
        mountainRock = 0;
        damp = 0;
        shingle = false;
    }
}
