package Ross.Modules.render;

import Ross.Modules.view.FrameSnapshot;

import static org.lwjgl.opengl.GL33.*;

import java.util.List;

/**
 * Draws one frame from whatever features and passes it is handed.
 *
 * Pipeline (each {@link #draw}):
 * <pre>
 *   upload the {@link FrameSnapshot} for the shaders
 *   features prepare, then cast their shadows into the {@link ShadowMap}
 *   BACKGROUND, OPAQUE, TRANSPARENT features → world buffer → post-process passes → screen
 *   UI features → screen (drawn on top of the post-processed world)
 * </pre>
 *
 * All methods, the constructor included, run on the GL thread.
 */
public final class Renderer {

    private final boolean          wireframe;
    private final ScreenTarget     screen;
    private final PostProcessChain postProcessChain;
    private final FrameUniforms    frameUniforms;
    private final ShadowMap        shadows;
    private boolean                shadowsOn = true;
    private Framebuffer            world;

    /**
     * @param width            of the window's framebuffer in pixels
     * @param height           as {@code width}
     * @param wireframe        draws solid geometry as lines
     * @param shadowResolution texels a side of each layer of the shadow map
     * @param shadowDistance   metres from the camera to which there are shadows
     */
    public Renderer(int width, int height, boolean wireframe, int shadowResolution, float shadowDistance) {
        this.wireframe   = wireframe;
        world            = new Framebuffer(width, height);
        screen           = new ScreenTarget(width, height);
        postProcessChain = new PostProcessChain();
        frameUniforms    = new FrameUniforms();
        shadows          = new ShadowMap(shadowResolution, shadowDistance);
    }

    /** Turns shadows off, or on again. */
    public void toggleShadows() {
        shadowsOn = !shadowsOn;
    }

    // ---- Per-frame ---------------------------------------------------------

    /**
     * Draws the frame and leaves the default framebuffer bound.
     *
     * @param view     the one snapshot that every feature and pass sees
     * @param features drawn by {@link RenderStage}, in list order within a stage
     * @param passes   applied to the world buffer in list order
     * @param seconds  since the previous frame
     */
    public void draw(FrameSnapshot view, List<RenderFeature> features, List<PostProcessPass> passes, double seconds) {
        RenderFrame worldFrame = new RenderFrame(view, world.getWidth(), world.getHeight(), seconds, 0);
        for (int i = 0; i < features.size(); i++) features.get(i).prepare(worldFrame);
        shadows.draw(view, features, frameUniforms, world.getHeight(), shadowsOn);

        frameUniforms.upload(view);
        world.bind();
        glViewport(0, 0, world.getWidth(), world.getHeight());
        // The UI stage of the previous frame left depth writes off, which would also stop the depth clear.
        glDepthMask(true);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        drawStage(RenderStage.BACKGROUND, features, worldFrame);
        if (wireframe) glPolygonMode(GL_FRONT_AND_BACK, GL_LINE);
        drawStage(RenderStage.OPAQUE, features, worldFrame);
        if (wireframe) glPolygonMode(GL_FRONT_AND_BACK, GL_FILL);
        // The copy costs bandwidth, so a world without such a feature does not pay for it.
        if (uses(RenderStage.TRANSPARENT, features)) {
            drawStage(RenderStage.TRANSPARENT, features,
                      new RenderFrame(view, world.getWidth(), world.getHeight(), seconds, world.copyDepth()));
        }

        postProcessChain.run(world, passes, screen);

        screen.bind();
        glViewport(0, 0, screen.getWidth(), screen.getHeight());
        drawStage(RenderStage.UI, features,
                  new RenderFrame(view, screen.getWidth(), screen.getHeight(), seconds, 0));
    }

    // ---- Resize ------------------------------------------------------------

    /** Call when the window's framebuffer changes size. */
    public void resize(int width, int height) {
        world.dispose();
        world = new Framebuffer(width, height);
        screen.resize(width, height);
        postProcessChain.resize();
    }

    // ---- Helpers -----------------------------------------------------------

    private static boolean uses(RenderStage stage, List<RenderFeature> features) {
        for (int i = 0; i < features.size(); i++) {
            if (features.get(i).stage() == stage) return true;
        }
        return false;
    }

    private void drawStage(RenderStage stage, List<RenderFeature> features, RenderFrame frame) {
        // Indexed, so that no iterator is allocated every frame.
        for (int i = 0; i < features.size(); i++) {
            RenderFeature feature = features.get(i);
            if (feature.stage() != stage) continue;
            // Every time, because a library a feature uses, such as RmlUi, may leave its own state behind.
            stage.begin();
            feature.draw(frame);
        }
    }
}
