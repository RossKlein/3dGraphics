package Ross.Modules.shaders;

/**
 * Shader for the procedural sky background pass.
 *
 * Loads GLSL from {@code res/shaders/sky/}.  Camera and sun come from the
 * {@code FrameData} uniform block, so there is nothing to set per frame.
 */
public class SkyShader extends Shader {

    private static final String VERT = "/shaders/sky/vertex.glsl";
    private static final String FRAG = "/shaders/sky/fragment.glsl";

    public SkyShader() {
        super(VERT, FRAG);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}
