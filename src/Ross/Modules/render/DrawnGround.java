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

    /** Where the middle point of a ring is from the camera, as {@code uRings} has it. */
    float middleX(int ring);
    float middleZ(int ring);

    /** Which kinds of ground there may be in a rectangle of the world near the camera: a bit for each, by its ordinal. */
    int kinds(float minX, float minZ, float maxX, float maxZ);

    /** Whether there may be water of a stream or pond in such a rectangle. */
    boolean wet(float minX, float minZ, float maxX, float maxZ);

    /** Cells along a side of the squares of {@link #coastSquares}, and the most there can be of them. */
    int COAST_SQUARE = 16, COAST_SQUARES = 1200;

    /**
     * The squares of the ground's own grid that waves may wash over.
     *
     * @param into takes for each the world step of its first corner, in x and z, and its ring; with room for {@link #COAST_SQUARES}
     * @return how many there are
     */
    int coastSquares(int[] into);

    /** The water of streams and ponds, laid out as the heights are: metres above the ground, and its flow in x and z. */
    int waterTexture();

    /** Makes room for the stones of the world, by slot. Bare ground shows them, as do shaders with {@code common/stone.glsl}. */
    void use(List<StoneRecipe> stones);

    /** Copies one texture of a stone in. The stone is not seen before its large one is there. */
    void upload(int slot, StoneRecipe.Part part, Texture texture);
}
