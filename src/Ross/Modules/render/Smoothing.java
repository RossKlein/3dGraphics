package Ross.Modules.render;

import Ross.Modules.shaders.SmoothingShader;
import Ross.Modules.view.FrameSnapshot;

import static org.lwjgl.opengl.GL33.*;

/**
 * Takes the jags off the picture of the world, and blurs it slightly far away, where leaves and the like are smaller than
 * a pixel. Or else it blends every frame with those before it, by {@link TemporalBlend}, which takes care of the edges too. Every world has it, before its own {@link PostProcessPass}es, because it needs the depth.
 *
 * Lives as long as the {@link Renderer}. GL thread only.
 */
public final class Smoothing {

    /** What is smoothed. */
    public enum Mode {
        TAA("TAA", true, false, false),
        TAA_AND_FAR("TAA + far blur", true, false, true),
        EDGES_AND_FAR("Edges + far blur", false, true, true),
        EDGES("Edges", false, true, false),
        OFF("Off", false, false, false);

        private final String  title;
        private final boolean blends, edges, blurs;

        Mode(String title, boolean blends, boolean edges, boolean blurs) {
            this.title  = title;
            this.blends = blends;
            this.edges  = edges;
            this.blurs  = blurs;
        }

        /** What it is called on screen. */
        public String title() { return title; }
    }

    private final SmoothingShader shader = new SmoothingShader();
    private final FullscreenQuad  quad   = new FullscreenQuad();
    private final TemporalBlend   blend  = new TemporalBlend(quad);
    private Mode                  mode   = Mode.TAA_AND_FAR;
    private Framebuffer           smoothed;   // null until needed

    Mode mode() { return mode; }

    void nextMode() {
        mode = Mode.values()[(mode.ordinal() + 1) % Mode.values().length];
        blend.forget();
    }

    /** Drops the buffer, so that the next frame makes one of the new size. */
    void resize() {
        if (smoothed != null) smoothed.dispose();
        smoothed = null;
        blend.resize();
    }

    /** Fills the {@code FrameData} block for drawing the world as {@link #run} needs it. */
    void upload(FrameSnapshot view, FrameUniforms uniforms, int width, int height) {
        if (mode.blends) uniforms.upload(view, view.view(), blend.shifted(view, width, height), blend.turn());
        else             uniforms.upload(view);
    }

    /**
     * @param depth   a texture with the depth of what is in {@code world}
     * @param seconds since the previous frame
     * @param skyZoom see {@link RenderFeature#skyZoom}
     * @return where the smoothed picture is: {@code world} itself if smoothing is off
     */
    Framebuffer run(FrameSnapshot view, Framebuffer world, int depth, double seconds, float skyZoom) {
        if (mode == Mode.OFF) return world;
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        Framebuffer picture = mode.edges || mode.blurs ? smooth(world, depth) : world;
        if (!mode.blends) return picture;
        return blend.run(view, picture.getColorTexture(), depth, world.getWidth(), world.getHeight(), seconds, skyZoom);
    }

    private Framebuffer smooth(Framebuffer world, int depth) {
        if (smoothed == null) smoothed = new Framebuffer(world.getWidth(), world.getHeight());
        smoothed.bind();
        glViewport(0, 0, smoothed.getWidth(), smoothed.getHeight());
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, depth);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, world.getColorTexture());
        shader.startShader();
        shader.setWork(mode.edges, mode.blurs);
        quad.draw();
        shader.stopShader();
        return smoothed;
    }
}