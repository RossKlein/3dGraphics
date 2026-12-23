package Ross.Modules.render;

/**
 * The ground as the terrain draws it, for a feature whose shaders include {@code common/ground.glsl}. It is what the
 * terrain drew last, so such a feature draws after the terrain. GL thread only.
 */
public interface DrawnGround {

    /** Binds the textures and the uniform block that {@code common/ground.glsl} reads. */
    void bind();

    /** Unbinds them again. */
    void unbind();
}
