package Ross.Modules.shaders;

import Ross.Modules.rock.RockCharacter;
import Ross.Modules.world.World;

/**
 * Shader for the geometry clipmap terrain.
 *
 * <p>Constants shared with Java (ring size) and rock colours reach both
 * stages as {@code #define}s built here.
 *
 * <h3>Per-ring uniforms (set once per ring per frame)</h3>
 * <ul>
 *   <li>{@code heightTex}, {@code colourTex} — sampler2D bound to texture units 0 and 1</li>
 *   <li>{@code coarseHeightTex}, {@code coarseColourTex} — those of the next coarser ring, on units 2 and 3</li>
 *   <li>{@code morphs}       — whether there is a coarser ring to morph towards</li>
 *   <li>{@code texOriginX/Y} — toroidal read offset (integers)</li>
 *   <li>{@code ringCenter}   — camera-relative XZ of ring center</li>
 *   <li>{@code ringStep}     — world units per cell</li>
 *   <li>{@code ringOriginStepX/Y} — world step-coord of cell ix=0, iz=0 (for world position)</li>
 * </ul>
 *
 * <p>Camera, sun and haze come from the {@code FrameData} uniform block.
 */
public class TerrainShader extends Shader {

    private static final String VERT = "/shaders/terrain/vertex.glsl";
    private static final String FRAG = "/shaders/terrain/fragment.glsl";

    /**
     * @param dry  the world's stone in arid places
     * @param damp its stone in humid ones
     */
    public TerrainShader(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        super(VERT, FRAG, defines(dry, damp));
        // Bind sampler uniforms to their fixed texture units (never change).
        startShader();
        uniform1i("heightTex", 0);
        uniform1i("colourTex", 1);
        uniform1i("coarseHeightTex", 2);
        uniform1i("coarseColourTex", 3);
        stopShader();
    }

    private static ShaderDefines defines(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        return new ShaderDefines()
                .put("RING_VERTS",       World.RING_VERTS)
                .put("RING_SKIRT_STEPS", World.RING_SKIRT_STEPS)
                .putColor("ROCK_LIGHT",  damp.light())
                .putColor("ROCK_DARK",   damp.dark())
                .putColor("DRY_LIGHT",   dry.light())
                .putColor("DRY_DARK",    dry.dark());
    }

    @Override
    protected void bindAttributes() {
        // No vertex attributes — vertex shader uses gl_VertexID only.
    }

    /**
     * Upload all per-ring uniforms.
     *
     * @param texOriginX      toroidal column offset (ring column 0 → this texture column)
     * @param texOriginZ      toroidal row offset
     * @param camRelCenterX   camera-relative X of ring center
     * @param camRelCenterZ   camera-relative Z of ring center
     * @param step            world units per cell
     * @param originStepX     world step-coordinate of ring column ix=0
     * @param originStepZ     world step-coordinate of ring row iz=0
     * @param morphs          whether the outer part morphs to the coarser ring bound on units 2 and 3
     */
    public void loadRing(int texOriginX, int texOriginZ,
                         float camRelCenterX, float camRelCenterZ,
                         float step,
                         int originStepX, int originStepZ,
                         boolean morphs) {
        uniform1i("texOriginX",      texOriginX);
        uniform1i("texOriginY",      texOriginZ);
        uniform2f("ringCenter",      camRelCenterX, camRelCenterZ);
        uniform1f("ringStep",        step);
        uniform1i("ringOriginStepX", originStepX);
        uniform1i("ringOriginStepY", originStepZ);
        uniform1i("morphs",          morphs ? 1 : 0);
    }
}
