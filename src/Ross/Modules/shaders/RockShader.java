package Ross.Modules.shaders;

import Ross.Modules.soil.SandRecipe;
import Ross.Modules.rock.RockCharacter;
import Ross.Modules.world.World;
import Ross.Modules.world.terrain.placement.PlateLie;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Shader for generated rocks. Its two vertex shaders share the fragment shader, so a rock looks the same however it is
 * drawn:
 *
 * <ul>
 *   <li>one mesh at a time, set by uniforms, for rocks on show and plain coloured things that stand among them</li>
 *   <li>{@link #instanced}, any number of copies in the ground, each read from a storage block</li>
 * </ul>
 *
 * <h3>Per-mesh uniforms</h3>
 * <ul>
 *   <li>{@code rockOffset} — camera-relative position of the mesh's origin</li>
 *   <li>{@code rockScale}  — size factor</li>
 *   <li>{@code rockTurn}   — rotation from the mesh's own space to world axes</li>
 *   <li>{@code flatTint}   — 0 for rock, {@link #SAND_TINT} or {@link #TEAL_TINT} for a plain colour</li>
 * </ul>
 *
 * <h3>Instanced</h3>
 * The storage block at {@link #INSTANCES} holds a record of {@link #INSTANCE_BYTES} per copy, in words:
 * <ol start="0">
 * <li>x, y, z: camera-relative position of the mesh's origin, floats; 3: its scale
 * <li value="4">turn, as in {@code RockPacking}
 * <li value="6">soil, as in {@code RockPacking}
 * <li>which pixels it has, for dissolving: from and to which threshold of {@code common/dither.glsl}, 0 to 1 in
 *     65535ths, the first in the low half
 * <li>metres across, a float, negative for a plate, which is bent to the ground
 * <li>in the low twelve bits the dampness of the climate, 0 to 1 in 4095ths, which decides the colour of the stone, in
 *     the next four which of the world's stones it is; then a signed byte each for x and z of the unit normal of the rock's beds in its mesh, in 127ths
 * <li>for a plate the number of its block in the storage block at {@link #LIES}, see {@code PlateLie}; for any other rock
 *     the metres that its undersides are let down, a float
 * </ol>
 *
 * <p>It finds the ground that the rocks stand in through {@code common/ground.glsl}, see {@code DrawnGround}.
 *
 * <p>Camera, sun and haze come from the {@code FrameData} uniform block.
 */
public class RockShader extends Shader {

    public static final float NO_TINT   = 0f;
    public static final float SAND_TINT = 1f;
    public static final float TEAL_TINT = 2f;

    /** Metres that a plate is at most bent from its plane to meet the ground. */
    public static final float BEND = PlateLie.FURTHEST;

    /** Binding point of the instance records. */
    public static final int INSTANCES      = 0;
    public static final int INSTANCE_BYTES = 44;
    /** Binding point of how the plates lie. */
    public static final int LIES           = 1;

    private static final String VERT      = "/shaders/rock/vertex.glsl";
    private static final String INSTANCED = "/shaders/rock/instanced.glsl";
    private static final String FRAG      = "/shaders/rock/fragment.glsl";
    private static final String DEPTH     = "/shaders/common/depth.glsl";

    private static final RockCharacter.Stone SHOWN_DRY  = new RockCharacter.Stone(0xC4C6C3, 0x939799);
    private static final RockCharacter.Stone SHOWN_DAMP = new RockCharacter.Stone(0x87909C, 0x545D68);

    // Fixed by layout qualifiers in the GLSL.
    private static final int OFFSET = 0;
    private static final int SCALE  = 1;
    private static final int TURN   = 2;
    private static final int TINT   = 3;
    private static final int ANCHOR = 4;
    private static final int CAMERA = 0;    // of the instanced vertex shader

    public RockShader() {
        super(VERT, FRAG, defines(SHOWN_DRY, SHOWN_DAMP));
    }

    private RockShader(ShaderDefines defines) {
        super(INSTANCED, FRAG, defines);
    }

    private RockShader(String fragment, ShaderDefines defines) {
        super(INSTANCED, fragment, defines);
    }

    /**
     * @param dry  the world's stone in arid places
     * @param damp its stone in humid ones
     */
    public static RockShader instanced(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        return new RockShader(inGround(dry, damp));
    }

    /**
     * As {@link #instanced}, for the copies that are only partly there. It discards pixels, which keeps the GPU from
     * skipping hidden ones early, so the rest are not drawn with it.
     */
    public static RockShader dissolving(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        return new RockShader(inGround(dry, damp).put("FADING", 1));
    }

    /**
     * As {@link #dissolving}, but depth alone, for the shadow map. It is also for copies between two levels of
     * detail: it draws them a little further from the sun, so that neither level is in the shadow of the other. The first
     * threshold of a record is here how far, 0 to 1, and all pixels count from 0.
     */
    public static RockShader dissolvingShadow(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        return new RockShader(DEPTH, inGround(dry, damp).put("FADING", 1).put("CASTING", 1));
    }

    /** As {@link #instanced}, but depth alone, for the shadow map. */
    public static RockShader shadow(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        return new RockShader(DEPTH, inGround(dry, damp));
    }

    private static ShaderDefines inGround(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        return StoneShader.sizes(defines(dry, damp))
                .put("GROUND",     1)
                .put("LOD_COUNT",  World.LOD_COUNT)
                .put("RING_VERTS", World.RING_VERTS)
                .put("SAND_METRES", SandRecipe.METRES)
                .put("SAND_SLOPE", SandRecipe.MAX_SLOPE)
                .put("BEND_MOST",  BEND)
                .put("LIE_SIDE",   PlateLie.SIDE)
                .put("LIE_WIDTH",  PlateLie.HALF_WIDTH)
                .put("LIE_HEIGHT", PlateLie.HALF_HEIGHT);
    }

    private static ShaderDefines defines(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        return new ShaderDefines()
                .putColor("ROCK_LIGHT", damp.light())
                .putColor("ROCK_DARK",  damp.dark())
                .putColor("DRY_LIGHT",  dry.light())
                .putColor("DRY_DARK",   dry.dark())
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

    /**
     * Says where the camera is, for the noise of an {@link #instanced} shader, which must be started. The position is
     * split into an anchor and the rest, because a float alone is too coarse for it far from the origin.
     *
     * @param anchorX whole multiple of 4096 metres, as is {@code anchorZ}
     * @param x       camera position from the anchor, as is {@code z}
     * @param y       camera height above sea level
     */
    public void loadCamera(int anchorX, int anchorZ, float x, float y, float z) {
        GL30.glUniform3i(ANCHOR, anchorX, 0, anchorZ);
        GL20.glUniform3f(CAMERA, x, y, z);
    }
}
