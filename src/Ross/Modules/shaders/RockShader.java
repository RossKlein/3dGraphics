package Ross.Modules.shaders;

import org.lwjgl.opengl.GL20;

/**
 * Shader for generated rocks, and for plain coloured things that stand among them.
 *
 * <h3>Per-mesh uniforms</h3>
 * <ul>
 *   <li>{@code rockOffset} — camera-relative position of the mesh's origin</li>
 *   <li>{@code rockScale}  — size factor</li>
 *   <li>{@code rockTurn}   — rotation from the mesh's own space to world axes</li>
 *   <li>{@code flatTint}   — 0 for rock, {@link #SAND_TINT} or {@link #TEAL_TINT} for a plain colour</li>
 * </ul>
 *
 * <p>Camera, sun and haze come from the {@code FrameData} uniform block.
 */
public class RockShader extends Shader {

    public static final float NO_TINT   = 0f;
    public static final float SAND_TINT = 1f;
    public static final float TEAL_TINT = 2f;

    private static final String VERT = "/shaders/rock/vertex.glsl";
    private static final String FRAG = "/shaders/rock/fragment.glsl";

    // Fixed by layout qualifiers in the GLSL.
    private static final int OFFSET = 0;
    private static final int SCALE  = 1;
    private static final int TURN   = 2;
    private static final int TINT   = 3;

    public RockShader() {
        super(VERT, FRAG, defines());
    }

    private static ShaderDefines defines() {
        return new ShaderDefines()
                .putColor("ROCK_LIGHT", 0xC6B496)
                .putColor("ROCK_DARK",  0x93836B)
                .putColor("SAND",       0xC9B68E)
                .putColor("TEAL",       0x1F8A8A);
    }

    @Override
    protected void bindAttributes() {
        // Locations are set by layout qualifiers in the vertex shader.
    }

    /**
     * Upload the uniforms of one mesh. The shader must be started.
     *
     * @param x    camera-relative position of the mesh's origin, as are {@code y} and {@code z}
     * @param turn 3 × 3 rotation, column by column
     * @param tint one of the {@code _TINT} constants
     */
    public void loadRock(float x, float y, float z, float scale, float[] turn, float tint) {
        GL20.glUniform3f(OFFSET, x, y, z);
        GL20.glUniform1f(SCALE, scale);
        GL20.glUniformMatrix3fv(TURN, false, turn);
        GL20.glUniform1f(TINT, tint);
    }
}
