package Ross.Modules.shaders;

import Ross.Modules.soil.SandRecipe;
import Ross.Modules.rock.RockCharacter;
import Ross.Modules.world.World;

/**
 * Shader for the geometry clipmap terrain.
 *
 * <p>Constants shared with Java (ring size) and rock colours reach both
 * stages as {@code #define}s built here.
 *
 * <h3>Uniforms</h3>
 * {@code ring} says which level is drawn. Heights, colours and where the rings lie come through
 * {@code common/ground.glsl}, see {@code DrawnGround}.
 *
 * <p>Camera, sun and haze come from the {@code FrameData} uniform block.
 */
public class TerrainShader extends Shader {

    private static final String VERT = "/shaders/terrain/vertex.glsl";
    private static final String FRAG = "/shaders/terrain/fragment.glsl";
    private static final String DEPTH = "/shaders/common/depth.glsl";

    /**
     * @param dry  the world's stone in arid places
     * @param damp its stone in humid ones
     */
    public TerrainShader(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        super(VERT, FRAG, defines(dry, damp));
    }

    private TerrainShader(ShaderDefines defines) {
        super(VERT, DEPTH, defines);
    }

    /** As the ground is drawn, but its depth alone, for the shadow map. */
    public static TerrainShader shadow(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        return new TerrainShader(defines(dry, damp));
    }

    private static ShaderDefines defines(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        return StoneShader.sizes(new ShaderDefines())
                .put("RING_VERTS",       World.RING_VERTS)
                .put("SAND_METRES", SandRecipe.METRES)
                .put("SAND_SLOPE", SandRecipe.MAX_SLOPE)
                .put("LOD_COUNT",        World.LOD_COUNT)
                .putColor("ROCK_LIGHT",  damp.light())
                .putColor("ROCK_DARK",   damp.dark())
                .putColor("DRY_LIGHT",   dry.light())
                .putColor("DRY_DARK",    dry.dark());
    }

    @Override
    protected void bindAttributes() {
        // No vertex attributes — vertex shader uses gl_VertexID only.
    }

    /** Picks the level that the next draw is of. The shader must be started. */
    public void loadRing(int lod) {
        uniform1i("ring", lod);
    }
}
