package Ross.Modules.render;

import Ross.Modules.math.Vec3f;
import Ross.Modules.shaders.ExposureShader;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.view.Rounding;

import static org.lwjgl.opengl.GL33.*;

/**
 * Shows the picture of the world as an eye sees it that gets used to the light: under trees and at night it opens slowly,
 * so that what is dark becomes brighter and richer in contrast, and closes again in the open. In the same step AgX maps the
 * light, which goes far beyond white, to what a screen can show. Every world has both. All to tune is in
 * {@code res/shaders/exposure/tuning.glsl}.
 *
 * <p>It is the last step before the UI. What blends frames or goes by fixed brightnesses, as {@link TemporalBlend} and
 * {@link GodRaysPass} do, has to come before it and see the picture as drawn.
 *
 * <p>All of it stays on the graphics card, so nothing waits for it. Lives as long as the {@link Renderer}. GL thread
 * only.
 */
final class EyeAdaptation {

    /** Size of the small picture that is measured. Even, as it is read in blocks of two by two. */
    private static final int WIDTH = 48, HEIGHT = 32;

    private final ExposureShader shrink  = new ExposureShader(ExposureShader.Step.SHRINK);
    private final ExposureShader measure = new ExposureShader(ExposureShader.Step.MEASURE);
    private final ExposureShader show    = new ExposureShader(ExposureShader.Step.SHOW);
    private final FullscreenQuad quad    = new FullscreenQuad();
    private final Framebuffer    small   = new Framebuffer(WIDTH, HEIGHT, GL_R16F);
    /** How far the eye is open, one pixel each, written in turn. */
    private final Framebuffer[]  open    = { new Framebuffer(1, 1, GL_R32F), new Framebuffer(1, 1, GL_R32F) };

    private int    latest;    // of those two
    private Object world;     // what was measured last, or null
    private Vec3f  place;     // and from where

    /**
     * Looks at the picture and opens or closes the eye a little. The {@code FrameData} block has to hold its frame.
     *
     * @param of      stands for the world that is shown: in another one the eye is used to the light at once
     * @param seconds since the last call
     */
    void measure(Framebuffer picture, Object of, FrameSnapshot view, double seconds) {
        boolean anew = of != world || TemporalBlend.jumped(place, view.cameraPos());
        world = of;
        place = view.cameraPos();

        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        draw(shrink, small, picture, null);

        Framebuffer before = open[latest];
        latest = 1 - latest;
        measure.startShader();
        measure.setSeconds(anew ? -1f : (float) seconds);
        draw(measure, open[latest], small, before);
    }

    /**
     * Draws the picture as the eye sees it, with depth test and blending off. The {@code FrameData} block has to hold the frame that it was
     * drawn with.
     *
     * @param rounding   how it is bent
     * @param glow       a texture of {@link Bloom} to add, or 0
     * @param toneMapped by AgX, or else what is brighter than white is cut off
     * @param corrected  whether greens are calmer, shadows cooler and highlights warmer
     */
    void show(Framebuffer picture, Rounding rounding, int glow, RenderTarget to, boolean toneMapped, boolean corrected) {
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        show.startShader();
        show.setToneMapped(toneMapped);
        show.setColourCorrected(corrected);
        show.setBlooms(glow != 0);
        show.setRounding(rounding);
        glActiveTexture(GL_TEXTURE2);
        glBindTexture(GL_TEXTURE_2D, glow);
        draw(show, to, picture, open[latest]);
    }

    /** @param second on texture unit 1, or null */
    private void draw(ExposureShader shader, RenderTarget to, Framebuffer first, Framebuffer second) {
        to.bind();
        glViewport(0, 0, to.getWidth(), to.getHeight());
        if (second != null) {
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, second.getColorTexture());
        }
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, first.getColorTexture());
        shader.startShader();
        quad.draw();
        shader.stopShader();
    }
}