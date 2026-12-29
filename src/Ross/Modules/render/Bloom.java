package Ross.Modules.render;

import Ross.Modules.shaders.BloomShader;

import static org.lwjgl.opengl.GL33.*;

/**
 * Lets what is brighter than white glow over what is around it ("bloom"): the sun mirrored in water, clouds and foam in the sun. The
 * picture is halved again and again, and all sizes are laid over each other, which makes a glow that is bright close by and reaches far.
 *
 * <p>{@link EyeAdaptation} adds it to the picture, which is not changed here. Lives as long as the {@link Renderer}. GL thread only.
 */
final class Bloom {

    /** The most halvings, and pixels that no side gets smaller than. */
    private static final int LEVELS = 6, LEAST = 4;

    private final BloomShader    shrink = new BloomShader(BloomShader.Step.SHRINK);
    private final BloomShader    widen  = new BloomShader(BloomShader.Step.WIDEN);
    private final FullscreenQuad quad   = new FullscreenQuad();
    /** From half the size of the picture down; empty until needed. */
    private Framebuffer[] levels = {};

    /** Drops the buffers, so that the next frame makes some of the new size. */
    void resize() {
        for (Framebuffer level : levels) level.dispose();
        levels = new Framebuffer[0];
    }

    /** @return a texture with the glow, as real light and not encoded. Leaves a buffer and a viewport of its own set, and blending off. */
    int run(Framebuffer picture) {
        if (levels.length == 0) levels = levels(picture.getWidth(), picture.getHeight());
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glActiveTexture(GL_TEXTURE0);

        shrink.startShader();
        for (int i = 0; i < levels.length; i++) {
            shrink.setFirst(i == 0);
            draw(i == 0 ? picture : levels[i - 1], levels[i]);
        }
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_SRC_ALPHA);
        widen.startShader();
        for (int i = levels.length - 1; i > 0; i--) draw(levels[i], levels[i - 1]);
        widen.stopShader();
        glDisable(GL_BLEND);
        return levels[0].getColorTexture();
    }

    private void draw(Framebuffer from, Framebuffer to) {
        to.bind();
        glViewport(0, 0, to.getWidth(), to.getHeight());
        glBindTexture(GL_TEXTURE_2D, from.getColorTexture());
        quad.draw();
    }

    private static Framebuffer[] levels(int width, int height) {
        int count = 1;
        while (count < LEVELS && Math.min(width, height) >> count + 1 >= LEAST) count++;
        Framebuffer[] levels = new Framebuffer[count];
        for (int i = 0; i < count; i++) {
            levels[i] = new Framebuffer(Math.max(width >> i + 1, 1), Math.max(height >> i + 1, 1), GL_R11F_G11F_B10F);
        }
        return levels;
    }
}
