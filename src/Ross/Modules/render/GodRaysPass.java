package Ross.Modules.render;

import Ross.Modules.shaders.GodRaysShader;
import Ross.Modules.shaders.SunMaskShader;

import static org.lwjgl.opengl.GL33.*;

/**
 * Post-processing pass that adds volumetric light shafts ("god rays") using
 * the Crytek radial-blur technique (GPU Gems 3, Chapter 13) — done correctly
 * with a dedicated sun occlusion mask rather than the full scene colour buffer.
 *
 * Two internal sub-passes each frame:
 *
 *   1. Sun mask — renders a white disc at the sun's screen-space UV position
 *      into a half-resolution internal FBO.  Everything else is black.
 *
 *   2. Radial blur + composite — blurs the sun mask radially toward the sun
 *      position, then adds the tinted result additively onto the scene.
 *
 * Because only the sun disc is blurred (not the full scene), there are no
 * ghost copies of horizon objects and no global haze.
 *
 * Both shaders read the sun from the {@code FrameData} uniform block, which is
 * still bound when the post-process chain runs.
 */
public class GodRaysPass implements PostProcessPass {

    // ---- Pass 1: sun mask ---------------------------------------------------
    private SunMaskShader sunMaskShader;
    private Framebuffer   sunMaskFbo;
    private int           maskW = 0;
    private int           maskH = 0;

    // ---- Pass 2: radial blur + composite -----------------------------------
    private GodRaysShader shader;

    // Shared by both sub-passes.
    private FullscreenQuad quad;

    // ---- PostProcessPass ---------------------------------------------------

    @Override
    public void init(GpuScope gpu) {
        sunMaskShader = gpu.own(new SunMaskShader(), SunMaskShader::exit);
        shader        = gpu.own(new GodRaysShader(), GodRaysShader::exit);
        quad          = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
        // The mask buffer is replaced when the output changes size, so free whichever exists at the end.
        gpu.own(this, GodRaysPass::disposeSunMask);
    }

    @Override
    public void run(int inputTexture, RenderTarget output) {
        int outW = output.getWidth();
        int outH = output.getHeight();

        ensureSunMaskFbo(Math.max(1, outW / 2), Math.max(1, outH / 2));

        // ---- Pass 1: render sun disc into the sun mask FBO -----------------
        sunMaskFbo.bind();
        glViewport(0, 0, maskW, maskH);
        glClear(GL_COLOR_BUFFER_BIT);

        sunMaskShader.startShader();
        quad.draw();
        sunMaskShader.stopShader();

        // ---- Restore the output target the chain already bound -------------
        output.bind();
        glViewport(0, 0, outW, outH);

        // ---- Pass 2: radial blur on sun mask, additive composite -----------
        shader.startShader();
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, inputTexture);

        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, sunMaskFbo.getColorTexture());

        quad.draw();

        shader.stopShader();

        // Always leave TEXTURE0 active to match GL conventions.
        glActiveTexture(GL_TEXTURE0);
    }

    // ---- Helpers -----------------------------------------------------------

    private void ensureSunMaskFbo(int w, int h) {
        if (sunMaskFbo != null && maskW == w && maskH == h) return;
        disposeSunMask();
        sunMaskFbo = new Framebuffer(w, h);
        maskW = w;
        maskH = h;
    }

    private void disposeSunMask() {
        if (sunMaskFbo == null) return;
        sunMaskFbo.dispose();
        sunMaskFbo = null;
    }
}
