package Ross.Modules.render;

/**
 * Where the map lies that {@code common/surroundings.glsl} looks up. Whoever makes it keeps it bound.
 *
 * @param x      of its middle, from the camera, as is {@code z}
 * @param across metres along a side
 */
public record Surroundings(float x, float z, float across) { }
