package Ross.Modules.world.terrain.stream;

import Ross.Modules.math.Vec3f;

/** A place that a world has all the ground around, whether or not a camera is there, see {@link TerrainStreamer}. In metres. */
public record Anchor(double x, double z) {

    public static Anchor at(Vec3f place) { return new Anchor(place.x(), place.z()); }
}