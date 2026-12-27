package Ross.Modules.render;

/** Where the sun does not get to, so that nothing there has to cast a shadow. */
public interface SunShade {

    /** The sun gets everywhere. */
    SunShade NONE = (x, y, z, radius) -> false;

    /**
     * Whether no direct sunlight reaches any of a sphere, nor whatever its shadow would fall on. When in doubt it does.
     *
     * @param x from the camera, as are {@code y} and {@code z}
     */
    boolean dark(float x, float y, float z, float radius);
}
