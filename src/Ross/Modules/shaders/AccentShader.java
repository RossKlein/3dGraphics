package Ross.Modules.shaders;

import Ross.Modules.tree.Bark;
import Ross.Modules.tree.BarkRecipe;
import Ross.Modules.tree.LeafPacker;
import org.lwjgl.opengl.GL20;

/**
 * Draws bushes, moss, dead wood and the like, each with all that it is covered with, see {@code res/shaders/accent}: one at a
 * time, or many copies at once. For those the storage block at 0 holds a record of {@link #INSTANCE_BYTES} per copy, in words:
 * x, y and z of its foot from the camera and times its size, floats; then the words of {@code AccentSquare}; and which pixels it
 * has, as {@link RockShader} has it.
 */
public final class AccentShader extends Shader {

    /** Texture units: arrays of the barks and of the pictures, each with their slopes. */
    public static final int BARKS = 0, BARK_SLOPES = 1, PICTURES = 2, PICTURE_SLOPES = 3;

    public static final int INSTANCE_BYTES = 32;

    private static final String VERT = "/shaders/accent/vertex.glsl", FRAG = "/shaders/accent/fragment.glsl";

    // Fixed by layout qualifiers in the GLSL.
    private static final int PLACE = 0, TURN = 1, DAMP = 2;

    private AccentShader(ShaderDefines defines) { super(VERT, FRAG, defines); }

    public static AccentShader lit() { return new AccentShader(defines()); }

    /** Depth alone, for the shadow map. It needs the pictures all the same, for their holes. */
    public static AccentShader shadow() { return new AccentShader(defines().put("DEPTH", 1)); }

    /** Many copies. {@code fading} for those that are only partly there, whose depth {@link #dissolvingDepth} has to have drawn. */
    public static AccentShader copies(boolean fading) { return new AccentShader(copied(defines(), fading)); }

    /** Depth alone, on the screen, of the copies that are only partly there. */
    public static AccentShader dissolvingDepth() { return new AccentShader(copied(defines().put("DEPTH", 1), true)); }

    /** As {@link #copies}, but depth alone, for the shadow map. */
    public static AccentShader copiesShadow(boolean fading) {
        ShaderDefines defines = copied(defines().put("DEPTH", 1), fading);
        return new AccentShader(fading ? defines.put("CASTING", 1) : defines);
    }

    private static ShaderDefines copied(ShaderDefines defines, boolean fading) {
        defines.put("COPIES", 1);
        return fading ? defines.put("FADING", 1) : defines;
    }

    private static ShaderDefines defines() {
        return new ShaderDefines().put("BARK_METRES", Bark.METRES).put("BARK_SLOPE", BarkRecipe.MAX_SLOPE).put("LEAF_SLOPE", LeafPacker.MAX_SLOPE);
    }

    @Override
    protected void bindAttributes() {
        // Locations are set by layout qualifiers in the vertex shader.
    }

    /** Where the foot of the next one is, from the camera, and how it is turned, radians. The shader must be started. */
    public void loadPlace(float x, float y, float z, float size, double turn) {
        GL20.glUniform4f(PLACE, x, y, z, size);
        GL20.glUniform2f(TURN, (float) Math.cos(turn), (float) Math.sin(turn));
    }

    /** From -1 for parched to 1 for lush, 0 for as it was painted. Not for {@link #shadow}. */
    public void loadDamp(float damp) { GL20.glUniform1f(DAMP, damp); }
}
