package Ross.Modules.render;

import Ross.Modules.math.Vec3f;

/**
 * A patch of water that mirrors what stands around it, for {@link Panorama}. The same patch is always the same object.
 *
 * @param place about its middle, on the water, in the world
 */
public record Mirror(Vec3f place) { }
