package Ross.Modules.shaders;

import Ross.Modules.stone.StoneRecipe;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Draws one mesh at a time with the textures of a stone, taken from an array bound to unit {@link #TEXTURES}: a fine one
 * for faces along the beds, one for faces that cut them and a large one over both, see {@code res/shaders/stone}.
 *
 * <p>Camera, sun and haze come from the {@code FrameData} uniform block.
 */
public class StoneShader extends Shader {

    public static final int TEXTURES = 0;

    private static final String VERT  = "/shaders/stone/vertex.glsl";
    private static final String FRAG  = "/shaders/stone/fragment.glsl";
    private static final String DEPTH = "/shaders/common/depth.glsl";

    // Fixed by layout qualifiers in the GLSL.
    private static final int OFFSET = 0;
    private static final int SCALE  = 1;
    private static final int TURN   = 2;
    private static final int BEDS   = 3;
    private static final int LAYERS = 4;
    private static final int LOOK   = 5;
    private static final int SEED   = 6;

    private StoneShader(String fragment) {
        super(VERT, fragment, sizes(new ShaderDefines()));
    }

    public static StoneShader lit() {
        return new StoneShader(FRAG);
    }

    /** As {@link #lit}, but depth alone, for the shadow map. */
    public static StoneShader shadow() {
        return new StoneShader(DEPTH);
    }

    /** What {@code common/stone.glsl} needs to know of the textures. */
    static ShaderDefines sizes(ShaderDefines defines) {
        return defines
                .put("DETAIL_METRES", StoneRecipe.DETAIL_METRES)
                .put("LARGE_METRES",  StoneRecipe.LARGE_METRES)
                .put("DETAIL_SLOPE",  StoneRecipe.DETAIL_SLOPE)
                .put("LARGE_SLOPE",   StoneRecipe.LARGE_SLOPE);
    }

    @Override
    protected void bindAttributes() {
        // Locations are set by layout qualifiers in the vertex shader.
    }

    /**
     * Upload the uniforms of one mesh. The shader must be started.
     *
     * @param x    camera-relative position of the mesh's origin, as are {@code y} and {@code z}
     * @param turn 3 x 3 rotation, column by column
     * @param beds the frame of the beds in the mesh's own space, column by column, their normal the second
     */
    public void loadMesh(float x, float y, float z, float scale, float[] turn, float[] beds) {
        GL20.glUniform3f(OFFSET, x, y, z);
        GL20.glUniform1f(SCALE, scale);
        GL20.glUniformMatrix3fv(TURN, false, turn);
        GL20.glUniformMatrix3fv(BEDS, false, beds);
    }

    /**
     * Upload which stone the next meshes are of. The shader must be started.
     *
     * @param detail layer of the fine texture along the beds, as {@code across} and {@code large} are of the others
     * @param colour which of the two sandstones it is coloured as
     * @param turns  whether its textures may be turned at random
     * @param seed   decides where on the textures a mesh lies
     */
    public void loadStone(int detail, int across, int large, StoneRecipe.Colour colour, boolean turns, int seed) {
        GL30.glUniform3i(LAYERS, detail, across, large);
        GL20.glUniform2f(LOOK, colour.ordinal(), turns ? 1f : 0f);
        GL30.glUniform1ui(SEED, seed);
    }
}
