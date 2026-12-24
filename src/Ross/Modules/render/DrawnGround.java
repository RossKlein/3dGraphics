package Ross.Modules.render;

import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.texture.Texture;

import java.util.List;

/**
 * The ground as the terrain draws it, for a feature whose shaders include {@code common/ground.glsl}. It is as the
 * terrain last prepared it, which every frame does before anything is drawn. GL thread only.
 */
public interface DrawnGround {

    /** Binds the textures and the uniform block that {@code common/ground.glsl} reads. */
    void bind();

    /** Unbinds them again. */
    void unbind();

    /** Makes room for the stones of the world, by slot. Bare ground shows them, as do shaders with {@code common/stone.glsl}. */
    void use(List<StoneRecipe> stones);

    /** Copies one texture of a stone in. The stone is not seen before its large one is there. */
    void upload(int slot, StoneRecipe.Part part, Texture texture);
}
