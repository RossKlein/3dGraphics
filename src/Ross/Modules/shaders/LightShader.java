package Ross.Modules.shaders;

import static org.lwjgl.opengl.GL20.glUniform1i;

/**
 * Lights what solid things have written, see {@code res/shaders/common/surface.glsl}: colour, shape and kind on texture units 0 to
 * 2, the depth on unit 3, and how open and how near each two by two pixels are on units 4 and 5. Camera, sun, haze and shadows come from their uniform blocks.
 */
public class LightShader extends Shader {

    // Fixed by a layout qualifier in the GLSL.
    private static final int OCCLUDED = 0, GLOSSY = 1;

    public LightShader() {
        super("/shaders/smoothing/vertex.glsl", "/shaders/light/fragment.glsl");
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }

    /** Whether units 4 and 5 hold anything, and things that stand close together darken each other. The shader must be started. */
    public void setOccluded(boolean on) { glUniform1i(OCCLUDED, on ? 1 : 0); }

    /** Whether leaves mirror the sun and the sky, see {@code common/gloss.glsl}. The shader must be started. */
    public void setGlossy(boolean on) { glUniform1i(GLOSSY, on ? 1 : 0); }
}