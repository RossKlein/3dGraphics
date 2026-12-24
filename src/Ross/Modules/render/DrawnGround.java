package Ross.Modules.render;

/**
 * The ground as the terrain draws it, for a feature whose shaders include {@code common/ground.glsl}. It is as the
 * terrain last prepared it, which every frame does before anything is drawn. GL thread only.
 */
public interface DrawnGround {

    /** Binds the textures and the uniform block that {@code common/ground.glsl} reads. */
    void bind();

    /** Unbinds them again. */
    void unbind();
}
