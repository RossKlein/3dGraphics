package Ross.Modules.shaders;

import Ross.Modules.math.Mat4f;

/**
 * Lit shader for static models, coloured by their normals.
 *
 * Loads GLSL from {@code res/shaders/static/}.  View and projection come from
 * the {@code FrameData} uniform block, so only the model matrix is set here.
 */
public class StaticShader extends Shader {

    private static final String VERTEX_SHADER_FILE = "/shaders/static/vertexShader.glsl";
    private static final String FRAGMENT_SHADER_FILE = "/shaders/static/fragmentShader.glsl";

    public StaticShader() {
        super(VERTEX_SHADER_FILE, FRAGMENT_SHADER_FILE);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "position");
        bindAttributeLocation(2, "normal");
    }

    /** Sets the model matrix, relative to the camera.  The shader must be started. */
    public void loadModel(Mat4f model) {
        bindUniformMatrix4fvLocation(model, "m", false);
    }
}
