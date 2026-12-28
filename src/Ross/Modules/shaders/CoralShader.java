package Ross.Modules.shaders;

import Ross.Modules.soil.SoilRecipe;
import Ross.Modules.world.World;

/**
 * Draws many copies of the corals at once, see {@code res/shaders/coral}. The storage block at 0 holds a record of
 * {@link #INSTANCE_BYTES} per copy, in words: x, y and z of its foot from the camera and the metres to a unit of its mesh,
 * floats; its turn, two words as in {@code RockPacking}; the colours of its body and tips as in {@code CoralSquare}; and which
 * pixels it has, as {@link RockShader} has it.
 *
 * <p>It finds the ground that they stand on through {@code common/ground.glsl}, see {@code DrawnGround}.
 */
public final class CoralShader extends Shader {

    public static final int INSTANCE_BYTES = 36;

    private static final String VERT  = "/shaders/coral/vertex.glsl";
    private static final String FRAG  = "/shaders/coral/fragment.glsl";
    private static final String DEPTH = "/shaders/common/depth.glsl";

    private CoralShader(String fragment, ShaderDefines defines) { super(VERT, fragment, defines); }

    /** @param fading for the copies that are only partly there, whose depth {@link #dissolvingDepth} has to have drawn */
    public static CoralShader lit(boolean fading) { return new CoralShader(FRAG, defines(fading)); }

    /** Depth alone, on the screen, of the copies that are only partly there. */
    public static CoralShader dissolvingDepth() { return new CoralShader(DEPTH, defines(true)); }

    /** As {@link #lit}, but depth alone, for the shadow map. */
    public static CoralShader shadow(boolean fading) {
        ShaderDefines defines = defines(fading);
        return new CoralShader(DEPTH, fading ? defines.put("CASTING", 1) : defines);
    }

    private static ShaderDefines defines(boolean fading) {
        ShaderDefines defines = new ShaderDefines()
                .put("LOD_COUNT",   World.LOD_COUNT)
                .put("RING_VERTS",  World.RING_VERTS)
                .put("SOIL_METRES", SoilRecipe.METRES)
                .put("SOIL_SLOPE",  SoilRecipe.MAX_SLOPE);
        return fading ? defines.put("FADING", 1) : defines;
    }

    @Override
    protected void bindAttributes() {
        // Locations are set by layout qualifiers in the vertex shader.
    }
}
