package Ross.Modules.render;

import static org.lwjgl.opengl.GL33.*;

/**
 * Represents the default OpenGL framebuffer (FBO 0 — the screen).
 *
 * Holds the screen's size for {@link Renderer}, and is the output of the last
 * post-process pass.
 */
final class ScreenTarget implements RenderTarget {

    private int width;
    private int height;

    ScreenTarget(int width, int height) {
        this.width  = width;
        this.height = height;
    }

    @Override public void bind()   { glBindFramebuffer(GL_FRAMEBUFFER, 0); }
    @Override public void unbind() { /* already on the default framebuffer */ }
    @Override public int getWidth()  { return width; }
    @Override public int getHeight() { return height; }

    void resize(int width, int height) {
        this.width  = width;
        this.height = height;
    }
}
