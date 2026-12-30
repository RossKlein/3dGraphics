package Ross.Modules.render;

import Ross.Modules.shaders.FadeShader;

import static org.lwjgl.opengl.GL33.*;

/**
 * Has one world fade in over the last picture of the one before, which goes on growing meanwhile, as if the camera still flew into it.
 *
 * <p>The picture is that of the screen without the UI. As the old world is freed by then, it is copied in each frame of a world that another
 * one follows. Lives as long as the {@link Renderer}. GL thread only.
 */
final class Fade {

    // ---- To tune ----
    private static final double SECONDS = 1.5;
    /**
     * How fast the old picture grows, by this share of its size in each second. That is what the Earth grows by at the end of the opening, so that
     * the camera is not seen to slow down as long as anything is left of it.
     */
    private static final double GROWS = 5.1;

    /**
     * Longest step of a frame. The first one of a world takes long and would swallow part of the fade, but the picture has to be as large after it as
     * if it had grown all the time.
     */
    private static final double MOST = 1 / 30.0, MOST_GROWN = .3;

    private final FadeShader     shader = new FadeShader();
    private final FullscreenQuad quad   = new FullscreenQuad();

    private Framebuffer old;     // or null while there is nothing to fade from
    private double      done;    // seconds of the fade, below 0 before its first frame
    private double      grown;   // seconds that the picture has grown for

    /** Remembers what is on the screen, in a frame of a world that another one follows. */
    void keep(ScreenTarget screen) {
        int width = screen.getWidth(), height = screen.getHeight();
        if (old != null && (old.getWidth() != width || old.getHeight() != height)) forget();
        if (old == null) old = new Framebuffer(width, height, GL_RGBA8);
        old.bind();
        glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
        glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_NEAREST);
        screen.bind();
        done = -1;
    }

    /** Draws over the screen what is left of the old picture, if anything is. */
    void draw(ScreenTarget screen, double seconds) {
        if (old == null) return;
        // In its first frame too, as the old picture is one frame old by then.
        grown = Math.min(SECONDS, (done < 0 ? 0 : grown) + Math.min(seconds, MOST_GROWN));
        done  = done < 0 ? 0 : done + Math.min(seconds, MOST);
        double share = done / SECONDS;
        if (share >= 1) {
            forget();
            return;
        }
        screen.bind();
        glViewport(0, 0, screen.getWidth(), screen.getHeight());
        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, old.getColorTexture());
        shader.startShader();
        shader.load((float) (1 - share * share * (3 - 2 * share)), (float) Math.exp(grown * GROWS));
        quad.draw();
        shader.stopShader();
        glDisable(GL_BLEND);
    }

    private void forget() {
        old.dispose();
        old = null;
    }
}