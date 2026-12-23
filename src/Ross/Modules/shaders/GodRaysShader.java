package Ross.Modules.shaders;

/**
 * Shader for the god-rays composite pass.
 *
 * Expects two texture inputs:
 *   unit 0 — {@code uScene}:     the rendered scene colour buffer
 *   unit 1 — {@code uOcclusion}: the sun mask (white disc on black), produced
 *                                 by {@link SunMaskShader} each frame
 *
 * The radial blur operates on the occlusion mask, not the scene buffer,
 * so only the actual sun disc produces rays — no ghost copies, no scene haze.
 */
public class GodRaysShader extends Shader {

    private static final String VERT = "/shaders/godrays/vertex.glsl";
    private static final String FRAG = "/shaders/godrays/fragment.glsl";

    public GodRaysShader() {
        super(VERT, FRAG);
        startShader();
        uniform1i("uScene",     0);
        uniform1i("uOcclusion", 1);
        stopShader();
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}
