package Ross.Modules.shaders;

/**
 * Shader for the sea, drawn over the solid world.
 *
 * Loads GLSL from {@code res/shaders/sea/}.  Camera and sun come from the
 * {@code FrameData} uniform block and the scene depth from texture unit 0, so
 * there is nothing to set per frame.
 */
public class SeaShader extends Shader {

    private static final String VERT = "/shaders/sea/vertex.glsl";
    private static final String FRAG = "/shaders/sea/fragment.glsl";

    public SeaShader() {
        super(VERT, FRAG);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}
