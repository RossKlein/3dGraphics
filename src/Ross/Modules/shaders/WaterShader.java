package Ross.Modules.shaders;

import Ross.Modules.world.World;

/**
 * Shader for the water of streams and ponds, drawn over the solid world and the sea.
 *
 * Loads GLSL from {@code res/shaders/water/}.  Camera and sun come from the
 * {@code FrameData} uniform block, the ground from {@code common/ground.glsl}.
 */
public class WaterShader extends Shader {

    private static final String VERT = "/shaders/water/vertex.glsl";
    private static final String FRAG = "/shaders/water/fragment.glsl";

    /** Seconds after which the water begins again, without a jump. */
    public static final int AGAIN = 4096;

    public WaterShader() {
        super(VERT, FRAG, new ShaderDefines()
                .put("RING_VERTS", World.RING_VERTS)
                .put("LOD_COUNT",  World.LOD_COUNT)
                .put("AGAIN",      AGAIN));
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aSquare");
    }

    /** Seconds that the water has flowed, 0 to {@link #AGAIN}. The shader must be started. */
    public void loadSeconds(float seconds) { uniform1f("uClock", seconds); }
}