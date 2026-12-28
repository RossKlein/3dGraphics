package Ross.Modules.render;

import Ross.Modules.math.Vec3f;
import Ross.Modules.profile.Profiler;
import Ross.Modules.view.FrameSnapshot;

import static org.lwjgl.opengl.GL33.*;

import java.util.List;

/**
 * Draws one frame from whatever features and passes it is handed.
 *
 * Pipeline (each {@link #draw}):
 * <pre>
 *   upload the {@link FrameSnapshot} for the shaders
 *   features prepare, then write what they draw by instances, for every picture, into the {@link FrameList}
 *   features cast their shadows into the {@link ShadowMap}
 *   near water, features draw into a side of the {@link Panorama}, now and then
 *   BACKGROUND features, OPAQUE ones, which write what they are
 *   {@link AmbientOcclusion} from their depth, then the {@link LightPass}, which lights them
 *   TRANSPARENT features → world buffer → smoothing → post-process passes → eye adaptation → screen
 *   UI features → screen (drawn on top of the finished world, and so as bright as they are made)
 * </pre>
 *
 * All methods, the constructor included, run on the GL thread.
 */
public final class Renderer {

    private final boolean          wireframe;
    private final ScreenTarget     screen;
    private final PostProcessChain postProcessChain;
    private final Smoothing        smoothing;
    private final LightPass        light;
    private final AmbientOcclusion occlusion;
    private final EyeAdaptation    eye;
    private final FrameUniforms    frameUniforms;
    private final ShadowMap        shadows;
    private final Panorama         panorama;
    private final FrameList        list  = new FrameList();
    private final GpuTimer         timer = new GpuTimer();
    private boolean                shadowsOn = true;
    private float                  pictureScale = 1;
    private boolean                toneMapped = true;
    private boolean                occluded   = true;
    private boolean                corrected  = true;
    private Framebuffer            world;    // made and replaced by fitWorld

    /**
     * @param width            of the window's framebuffer in pixels
     * @param height           as {@code width}
     * @param wireframe        draws solid geometry as lines
     * @param shadowResolution texels a side of each layer of the shadow map
     * @param shadowDistance   metres from the camera to which there are shadows
     */
    public Renderer(int width, int height, boolean wireframe, int shadowResolution, float shadowDistance) {
        this.wireframe   = wireframe;
        screen           = new ScreenTarget(width, height);
        postProcessChain = new PostProcessChain();
        smoothing        = new Smoothing();
        light            = new LightPass();
        occlusion        = new AmbientOcclusion();
        eye              = new EyeAdaptation();
        frameUniforms    = new FrameUniforms();
        shadows          = new ShadowMap(shadowResolution, shadowDistance);
        panorama         = new Panorama();
    }

    /** Times what is drawn; a frame has to be opened on it before {@link #draw}. */
    public GpuTimer timer() { return timer; }

    /** Turns shadows off, or on again. */
    public void toggleShadows() {
        shadowsOn = !shadowsOn;
    }

    /** Draws the world with this share of the screen's pixels, across and up, from the next frame on. The UI has them all. */
    public void setPictureScale(float share) {
        pictureScale = share;
    }

    /** Whether AgX maps bright light to the screen, from the next frame on, or it is cut off at white. */
    public void setToneMapped(boolean on) {
        toneMapped = on;
    }

    /** Whether the finished picture gets its colour correction, from the next frame on. */
    public void setColourCorrected(boolean on) {
        corrected = on;
    }

    /** Whether things that stand close together keep the light of the sky off each other, from the next frame on. */
    public void setAmbientOcclusion(boolean on) {
        occluded = on;
    }

    public Smoothing.Mode smoothing() { return smoothing.mode(); }

    /** Goes on to the next way of smoothing the picture; after the last comes the first. */
    public void nextSmoothing() {
        smoothing.nextMode();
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
        fitWorld();
        Sight       sight      = Sight.of(view);
        RenderFrame worldFrame = new RenderFrame(view, sight, world.getWidth(), world.getHeight(), seconds, 0, world::copyDepth,
                                                 world::copySmaller, light::kinds);
        SunShade shade      = SunShade.NONE;
        float    groundAway = 0;
        for (int i = 0; i < features.size(); i++) if (features.get(i).shade() != null) shade = features.get(i).shade();
        frameUniforms.setClouded(shade != SunShade.NONE);
        frameUniforms.upload(view);
        try (Profiler.Scope s = timer.scope("prepare")) {
            for (int i = 0; i < features.size(); i++) {
                try (Profiler.Scope f = timer.scope(name(features.get(i)))) {
                    features.get(i).prepare(worldFrame);
                }
            }
        }
        for (int i = 0; i < features.size(); i++) groundAway = Math.max(groundAway, features.get(i).groundAway());
        shadows.place(view, world.getHeight(), shadowsOn, shade, groundAway);
        Vec3f water = null;
        for (int i = 0; i < features.size(); i++) if (features.get(i).mirrors() != null) water = features.get(i).mirrors();
        panorama.place(view, water, seconds);
        try (Profiler.Scope s = Profiler.scope("instances")) {
            list.begin();
            fill(features, worldFrame);
        }
        try (Profiler.Scope s = timer.scope("shadows")) {
            shadows.draw(view, features, frameUniforms, timer);
        }
        try (Profiler.Scope s = timer.scope("panorama")) {
            panorama.draw(view, features, frameUniforms, timer);
        }

        smoothing.upload(view, frameUniforms, world.getWidth(), world.getHeight());
        world.bind();
        glViewport(0, 0, world.getWidth(), world.getHeight());
        // The UI stage of the previous frame left depth writes off, which would also stop the depth clear.
        glDepthMask(true);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        drawStage(RenderStage.BACKGROUND, features, worldFrame);
        light.begin(world);
        if (wireframe) glPolygonMode(GL_FRONT_AND_BACK, GL_LINE);
        drawStage(RenderStage.OPAQUE, features, worldFrame);
        if (wireframe) glPolygonMode(GL_FRONT_AND_BACK, GL_FILL);
        boolean seenThrough = uses(RenderStage.TRANSPARENT, features);
        int     depth       = world.copyDepth();
        if (occluded) {
            try (Profiler.Scope s = timer.scope("ambient occlusion")) {
                occlusion.run(world, depth);
            }
        }
        try (Profiler.Scope s = timer.scope("light")) {
            light.run(world, depth, occluded ? occlusion : null);
        }
        if (seenThrough) {
            drawStage(RenderStage.TRANSPARENT, features,
                      new RenderFrame(view, sight, world.getWidth(), world.getHeight(), seconds, depth, world::copyDepth,
                                      world::copySmaller, light::kinds));
            // The sea has written its own, or its waves would be taken for the ground under them and smear as the camera moves.
            if (smoothing.mode() != Smoothing.Mode.OFF) depth = world.copyDepth();
        }

        Framebuffer picture;
        try (Profiler.Scope s = timer.scope("smoothing")) {
            picture = smoothing.run(view, world, depth);
        }
        // The passes and the UI are not to be shifted.
        frameUniforms.upload(view);

        // Before the passes, so that the glare of the sun does not close the eye. The list of features is a world's own.
        try (Profiler.Scope s = timer.scope("eye adaptation")) {
            eye.measure(picture, features, view, seconds);
        }
        try (Profiler.Scope s = timer.scope("post-processing")) {
            picture = postProcessChain.run(picture, passes);
        }
        try (Profiler.Scope s = timer.scope("exposure")) {
            eye.show(picture, screen, toneMapped, corrected);
        }

        screen.bind();
        glViewport(0, 0, screen.getWidth(), screen.getHeight());
        drawStage(RenderStage.UI, features,
                  new RenderFrame(view, sight, screen.getWidth(), screen.getHeight(), seconds, 0, () -> 0, () -> 0, () -> 0));
        list.end();
    }

    /** In the order of drawing, because that is the order in which the graphics card then reads the list. */
    private void fill(List<RenderFeature> features, RenderFrame frame) {
        for (int layer = 0; layer < ShadowFrame.LAYERS; layer++) {
            ShadowFrame shadow = shadows.due(layer);
            if (shadow == null) continue;
            try (Profiler.Scope s = Profiler.scope(ShadowMap.LAYER_NAMES[layer])) {
                for (int i = 0; i < features.size(); i++) features.get(i).listShadow(shadow, list);
            }
        }
        if (panorama.due() != null) {
            try (Profiler.Scope s = Profiler.scope("panorama")) {
                for (int i = 0; i < features.size(); i++) features.get(i).listPanorama(panorama.due(), list);
            }
        }
        try (Profiler.Scope s = Profiler.scope("screen")) {
            for (int i = 0; i < features.size(); i++) features.get(i).list(frame, list);
        }
    }

    // ---- Resize ------------------------------------------------------------

    /** Call when the window's framebuffer changes size. */
    public void resize(int width, int height) {
        screen.resize(width, height);
    }

    /** Only between frames, as a frame is drawn with one size from start to end. */
    private void fitWorld() {
        int width  = Math.max(1, Math.round(screen.getWidth()  * pictureScale));
        int height = Math.max(1, Math.round(screen.getHeight() * pictureScale));
        if (world != null && world.getWidth() == width && world.getHeight() == height) return;
        if (world != null) world.dispose();
        world = new Framebuffer(width, height);
        postProcessChain.resize();
        smoothing.resize();
        light.resize();
        occlusion.resize();
    }

    // ---- Helpers -----------------------------------------------------------

    private static boolean uses(RenderStage stage, List<RenderFeature> features) {
        for (int i = 0; i < features.size(); i++) {
            if (features.get(i).stage() == stage) return true;
        }
        return false;
    }

    /** What a feature is called in a profile. */
    static String name(RenderFeature feature) {
        return feature.getClass().getSimpleName();
    }

    private void drawStage(RenderStage stage, List<RenderFeature> features, RenderFrame frame) {
        if (!uses(stage, features)) return;
        try (Profiler.Scope s = timer.scope(stage.label())) {
            drawAll(stage, features, frame);
        }
    }

    private void drawAll(RenderStage stage, List<RenderFeature> features, RenderFrame frame) {
        // Indexed, so that no iterator is allocated every frame.
        for (int i = 0; i < features.size(); i++) {
            RenderFeature feature = features.get(i);
            if (feature.stage() != stage) continue;
            // Every time, because a library a feature uses, such as RmlUi, may leave its own state behind.
            stage.begin();
            try (Profiler.Scope f = timer.scope(name(feature))) {
                feature.draw(frame);
            }
        }
        for (int i = 0; i < features.size(); i++) {
            RenderFeature feature = features.get(i);
            if (feature.stage() != stage || !feature.drawsLast()) continue;
            stage.begin();
            try (Profiler.Scope s = timer.scope("last"); Profiler.Scope f = timer.scope(name(feature))) {
                feature.drawLast(frame);
            }
        }
    }
}
