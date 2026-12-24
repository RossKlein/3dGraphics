package Ross.Modules.shaders;

import Ross.Modules.math.Mat4f;

/**
 * Unlit per-vertex colour, for 2D overlays.
 *
 * Loads GLSL from {@code res/shaders/flat/}.  It does not read the
 * {@code FrameData} block: the whole transform is set by the caller.
 */
public class FlatShader extends Shader {

    private static final String VERT = "/shaders/flat/vertex.glsl";
    private static final String FRAG = "/shaders/flat/fragment.glsl";

    public FlatShader() {
        super(VERT, FRAG);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "position");
        bindAttributeLocation(1, "color");
    }

    /** Sets the matrix taking vertex positions to clip space.  The shader must be started. */
    public void loadTransform(Mat4f transform) {
        bindUniformMatrix4fvLocation(transform, "uTransform", false);
    }
}
