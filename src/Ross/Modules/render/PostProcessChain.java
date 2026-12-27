package Ross.Modules.render;

import static org.lwjgl.opengl.GL33.*;

import java.util.List;

/**
 * Drives a world's post-processing passes, between the smoothed picture and {@link EyeAdaptation}.
 *
 * Pipeline (called from {@link Renderer#draw}):
 *
 *   worldFBO color texture
 *         ↓
 *   pass[0] → ping FBO
 *         ↓
 *   pass[1] → pong FBO
 *         ↓
 *      ...
 *         ↓
 *   pass[n-1] → whichever of the two is its turn
 *
 * With zero passes nothing is drawn: the result is the world FBO itself.
 *
 * Must be created on the GL thread.
 */
final class PostProcessChain {

    // Written in turn; each null until needed, and again after a resize.
    private final Framebuffer[] pingPong = new Framebuffer[2];

    // ---- Resize ------------------------------------------------------------

    /** Drops the ping-pong buffers, so that the next run that needs them makes them at the new size. */
    void resize() {
        for (int i = 0; i < pingPong.length; i++) {
            if (pingPong[i] != null) pingPong[i].dispose();
            pingPong[i] = null;
        }
    }

    // ---- Per-frame ---------------------------------------------------------

    /**
     * Run the chain. Called from the GL thread after the world has been
     * rendered into {@code world} and smoothed.
     *
     * @return where the result is: {@code world} itself if there are no passes
     */
    Framebuffer run(Framebuffer world, List<PostProcessPass> passes) {
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);

        Framebuffer picture = world;
        for (int i = 0; i < passes.size(); i++) {
            Framebuffer out = pingPong[i % 2];
            if (out == null) out = pingPong[i % 2] = new Framebuffer(world.getWidth(), world.getHeight());
            out.bind();
            glViewport(0, 0, out.getWidth(), out.getHeight());
            passes.get(i).run(picture.getColorTexture(), out);
            picture = out;
        }
        return picture;
    }
}