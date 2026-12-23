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

    // ---- The ground so far ------------------------------------------------

    /** Metres above sea level; the sea floor is negative. */
    double height;
    /** Soil colour as 0xRRGGBB. */
    int soil;
    /** 0 to 1: how bare the rock is. */
    double rock;
    /** Whether the point lies in front of a cliff line, where beach goes whatever grows behind it. */
    boolean beforeCliff;

    // ---- Scratch space of single layers -----------------------------------

    final CliffLayer.Shape cliff = new CliffLayer.Shape();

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
    }
}
