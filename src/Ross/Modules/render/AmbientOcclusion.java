package Ross.Modules.render;

import Ross.Modules.shaders.OcclusionShader;

import static org.lwjgl.opengl.GL33.*;
import static org.lwjgl.opengl.GL45.glTextureBarrier;

/**
 * Darkens the solid world where things stand close together and keep each other's light off: at the foot of rocks and trunks, in
 * bushes, under ledges ("GTAO", see {@code occlusion/gather.glsl}). Only the light of the sky and the ground is taken, which every
 * surface writes the share of into the picture's alpha. All but the last step is done on half the pixels across and up.
 *
 * <p>Goes between the solid world and what is seen through, so that water and clouds are not darkened by what is behind them.
 * Lives as long as the {@link Renderer}. GL thread only.
 */
final class AmbientOcclusion {

    private final OcclusionShader shrink = new OcclusionShader(OcclusionShader.Step.SHRINK);
    private final OcclusionShader gather = new OcclusionShader(OcclusionShader.Step.GATHER);
    private final OcclusionShader lay    = new OcclusionShader(OcclusionShader.Step.LAY);
    private final FullscreenQuad  quad   = new FullscreenQuad();
    /** Half the size of the picture; null until needed. */
    private Framebuffer nearness, open;

    /** Drops the buffers, so that the next frame makes some of the new size. */
    void resize() {
        if (nearness == null) return;
        nearness.dispose();
        open.dispose();
        nearness = open = null;
    }

    /**
     * Leaves {@code world} bound. The {@code FrameData} block has to hold the camera that it was drawn with.
     *
     * @param depth a texture with the depth of what is in {@code world}
     */
    void run(Framebuffer world, int depth) {
        if (nearness == null) {
            int width = (world.getWidth() + 1) / 2, height = (world.getHeight() + 1) / 2;
            nearness = new Framebuffer(width, height, GL_R32F);
            open     = new Framebuffer(width, height, GL_R16F);
        }
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        draw(shrink, nearness, depth);
        draw(gather, open, nearness.getColorTexture(), depth);
        // The last step reads the picture that it draws to, which is allowed for a pixel's own colour after this.
        glTextureBarrier();
        draw(lay, world, open.getColorTexture(), nearness.getColorTexture(), depth, world.getColorTexture());
        glActiveTexture(GL_TEXTURE3);
        glBindTexture(GL_TEXTURE_2D, 0);
        glActiveTexture(GL_TEXTURE0);
    }

    private void draw(OcclusionShader shader, Framebuffer to, int... textures) {
        to.bind();
        glViewport(0, 0, to.getWidth(), to.getHeight());
        for (int unit = 0; unit < textures.length; unit++) {
            glActiveTexture(GL_TEXTURE0 + unit);
            glBindTexture(GL_TEXTURE_2D, textures[unit]);
        }
        shader.startShader();
        quad.draw();
        shader.stopShader();
    }
}
