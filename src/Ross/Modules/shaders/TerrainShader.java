package Ross.Modules.shaders;

import Ross.Modules.soil.SoilRecipe;
import Ross.Modules.world.World;

/**
 * Shader for the geometry clipmap terrain.
 *
 * <p>Constants shared with Java (ring size) reach both stages as
 * {@code #define}s built here.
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
    private static final String PANORAMA = "/shaders/terrain/panorama.glsl";

    public TerrainShader() {
        this(FRAG);
    }

    private TerrainShader(String fragment) {
        this(fragment, defines());
    }

    private TerrainShader(String fragment, ShaderDefines defines) {
        super(VERT, fragment, defines);
    }

    /** The ground in the panorama that water mirrors. */
    public static TerrainShader panorama() { return new TerrainShader(PANORAMA, defines().put("PANORAMA", 1)); }

    /** As the ground is drawn, but its depth alone. */
    public static TerrainShader depth() {
        return new TerrainShader(DEPTH);
    }

    private static ShaderDefines defines() {
        return GrassKinds.pictures(StoneShader.sizes(new ShaderDefines()))
                .put("RING_VERTS",       World.RING_VERTS)
                .put("SOIL_METRES", SoilRecipe.METRES)
                .put("SOIL_SLOPE", SoilRecipe.MAX_SLOPE)
                .put("LOD_COUNT",        World.LOD_COUNT);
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
