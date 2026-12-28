package Ross.Modules.render;

import Ross.Modules.shaders.OcclusionShader;

import static org.lwjgl.opengl.GL33.*;

/**
 * Finds where things stand close together and keep each other's light off: at the foot of rocks and trunks, in bushes, under ledges
 * ("GTAO", see {@code occlusion/gather.glsl}). Works on half the pixels across and up, from the depth of the solid world alone. The
 * {@link LightPass} then takes that much off the light of the sky and the ground.
 *
 * <p>Lives as long as the {@link Renderer}. GL thread only.
 */
final class AmbientOcclusion {

    private final OcclusionShader shrink = new OcclusionShader(OcclusionShader.Step.SHRINK);
    private final OcclusionShader gather = new OcclusionShader(OcclusionShader.Step.GATHER);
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

    /** How near the world is, for every two by two pixels, as 1 / metres. A texture that {@link #run} fills. */
    int nearness() { return nearness.getColorTexture(); }

    /** How much of the light from around reaches each of those, 0 to 1. As {@link #nearness}. */
    int open() { return open.getColorTexture(); }

    /**
     * Leaves a buffer and a viewport of its own set. The {@code FrameData} block has to hold the camera that it was drawn with.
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
