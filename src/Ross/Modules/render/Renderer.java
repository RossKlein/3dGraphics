package Ross.Modules.render;

import Ross.Modules.profile.Profiler;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.view.Rounding;

import static org.lwjgl.opengl.GL33.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws one frame from whatever features and passes it is handed.
 *
 * Pipeline (each {@link #draw}):
 * <pre>
 *   upload the {@link FrameSnapshot} for the shaders
 *   features prepare, then write what they draw by instances, for every picture, into the {@link FrameList}
 *   BACKGROUND features, OPAQUE ones, which write what they are
 *   features cast their shadows into the {@link ShadowMap}, only where that picture needs them, see {@link ShadowMarks}
 *   near water, features draw into a side of the {@link Panorama}, now and then
 *   SHADED features, which look up those shadows
 *   {@link AmbientOcclusion} from their depth, then the {@link LightPass}, which lights them
 *   TRANSPARENT features → world buffer → smoothing → post-process passes → {@link Bloom}, eye adaptation with {@link Rounding}, {@link Fade} → screen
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
    private final Bloom            bloom;
    private final EyeAdaptation    eye;
    private final Fade             fade;
    private final FrameUniforms    frameUniforms;
    private final ShadowMap        shadows;
    private final Panorama         panorama;
    private final FrameList        list  = new FrameList();
    private final FrameHelpers     helpers = new FrameHelpers();
    private final List<RenderFeature> finding = new ArrayList<>();
    /** What is to be worked out in this frame, in the order of the list and in that of the work. */
    private final List<Listing>    listings = new ArrayList<>(), longestFirst = new ArrayList<>();
    private final GpuTimer         timer = new GpuTimer();
    private boolean                shadowsOn = true;
    private float                  pictureScale = 1;
    private boolean                toneMapped = true;
    private boolean                occluded   = true;
    private boolean                corrected  = true;
    private boolean                shafts     = true;
    private boolean                glossy     = true;
    private boolean                blooms     = true;
    private Framebuffer            world;    // made and replaced by fitWorld
    private boolean                rehearses;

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
        bloom            = new Bloom();
        eye              = new EyeAdaptation();
        fade             = new Fade();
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

    /**
     * Whether the air is lit in shafts of light, from the next frame on. Without them there are the {@link GodRaysPass rays} from before, to
     * compare the two for now.
     */
    public void setLightShafts(boolean on) {
        shafts = on;
    }

    /** Whether leaves mirror the sun and the sky, from the next frame on. */
    public void setGlossyLeaves(boolean on) {
        glossy = on;
    }

    /** Whether what is brighter than white glows, from the next frame on. */
    public void setBloom(boolean on) {
        blooms = on;
    }

    public Smoothing.Mode smoothing() { return smoothing.mode(); }

    /** Goes on to the next way of smoothing the picture; after the last comes the first. */
    public void nextSmoothing() {
        smoothing.nextMode();
    }

    // ---- Per-frame ---------------------------------------------------------

    /**
     * Draws a frame of a world that is not shown yet, so that its first one that is takes no longer than others: what that needs is on the graphics
     * card by then, and all that draws it has run before. Leaves alone what goes from one frame to the next, so that nothing is seen of it in the
     * world that is shown. Before {@link #draw}.
     */
    public void rehearse(FrameSnapshot seen, List<RenderFeature> features) {
        rehearses = true;
        try {
            draw(seen, features, List.of(), false, 0);
        } finally {
            rehearses = false;
        }
    }

    /**
     * Draws the frame and leaves the default framebuffer bound.
     *
     * @param seen     what the camera sees. Every feature and pass gets the one snapshot that is drawn for it, see {@link Rounding}, but the UI this one
     * @param features drawn by {@link RenderStage}, in list order within a stage
     * @param passes   applied to the world buffer in list order
     * @param leadsOn  whether the world that is shown after this one is to fade in over its last picture
     * @param seconds  since the previous frame
     */
    public void draw(FrameSnapshot seen, List<RenderFeature> features, List<PostProcessPass> passes, boolean leadsOn, double seconds) {
        fitWorld();
        Rounding      rounding = Rounding.of(seen);
        FrameSnapshot view     = rounding.drawn();
        Sight       sight      = Sight.of(view);
        RenderFrame worldFrame = new RenderFrame(view, sight, world.getWidth(), world.getHeight(), seconds, 0, world::copyDepth,
                                                 world::copySmaller, shafts, light::kinds);
        SunShade shade      = SunShade.NONE;
        float    groundAway = 0;
        for (int i = 0; i < features.size(); i++) if (features.get(i).shade() != null) shade = features.get(i).shade();
        frameUniforms.setClouded(shade != SunShade.NONE);
        frameUniforms.upload(view);
        try (Profiler.Scope s = timer.scope("prepare")) {
            finding.clear();
            for (int i = 0; i < features.size(); i++) if (features.get(i).finds()) finding.add(features.get(i));
            helpers.run(() -> prepare(features, worldFrame), finding, feature -> "find: " + name(feature), feature -> feature.find(worldFrame));
            for (int i = 0; i < finding.size(); i++) finding.get(i).sendFound();
        }
        for (int i = 0; i < features.size(); i++) groundAway = Math.max(groundAway, features.get(i).groundAway());
        Surroundings around = null;
        for (int i = 0; i < features.size(); i++) if (features.get(i).surroundings() != null) around = features.get(i).surroundings();
        frameUniforms.setAround(around);
        shadows.place(view, world.getHeight(), shadowsOn, shade, groundAway);
        List<Mirror> mirrors = List.of();
        for (int i = 0; i < features.size(); i++) if (!features.get(i).mirrors().isEmpty()) mirrors = features.get(i).mirrors();
        panorama.place(view, mirrors, seconds);
        try (Profiler.Scope s = Profiler.scope("instances")) {
            list.begin();
            fill(features, worldFrame);
        }
        uploadShifted(view);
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
        castShadows(view, features, worldFrame);
        if (wireframe) glPolygonMode(GL_FRONT_AND_BACK, GL_LINE);
        drawStage(RenderStage.SHADED, features, worldFrame);
        if (wireframe) glPolygonMode(GL_FRONT_AND_BACK, GL_FILL);
        boolean seenThrough = uses(RenderStage.TRANSPARENT, features);
        int     depth       = world.copyDepth();
        if (occluded) {
            try (Profiler.Scope s = timer.scope("ambient occlusion")) {
                occlusion.run(world, depth);
            }
        }
        try (Profiler.Scope s = timer.scope("light")) {
            light.run(world, depth, occluded ? occlusion : null, glossy);
        }
        if (seenThrough) {
            drawStage(RenderStage.TRANSPARENT, features,
                      new RenderFrame(view, sight, world.getWidth(), world.getHeight(), seconds, depth, world::copyDepth,
                                      world::copySmaller, shafts, light::kinds));
            // The sea has written its own, or its waves would be taken for the ground under them and smear as the camera moves.
            if (smoothing.mode() != Smoothing.Mode.OFF) depth = world.copyDepth();
        }

        if (rehearses) {
            list.end();
            return;
        }

        Framebuffer picture;
        try (Profiler.Scope s = timer.scope("smoothing")) {
            float skyZoom = 1;
            for (int i = 0; i < features.size(); i++) skyZoom *= features.get(i).skyZoom();
            picture = smoothing.run(view, world, depth, seconds, skyZoom);
        }
        // The passes and the UI are not to be shifted.
        frameUniforms.upload(view);

        // Before the passes, so that the glare of the sun does not close the eye. The list of features is a world's own.
        try (Profiler.Scope s = timer.scope("eye adaptation")) {
            eye.measure(picture, features, view, seconds);
        }
        try (Profiler.Scope s = timer.scope("post-processing")) {
            picture = postProcessChain.run(picture, shafts ? passes.stream().filter(pass -> !(pass instanceof GodRaysPass)).toList() : passes);
        }
        int glow = 0;
        if (blooms) {
            try (Profiler.Scope s = timer.scope("bloom")) {
                glow = bloom.run(picture);
            }
        }
        try (Profiler.Scope s = timer.scope("exposure")) {
            eye.show(picture, rounding, glow, screen, toneMapped, corrected);
        }
        try (Profiler.Scope s = timer.scope("fade")) {
            if (leadsOn) fade.keep(screen); else fade.draw(screen, seconds);
        }

        screen.bind();
        glViewport(0, 0, screen.getWidth(), screen.getHeight());
        drawStage(RenderStage.UI, features,
                  new RenderFrame(seen, sight, screen.getWidth(), screen.getHeight(), seconds, 0, () -> 0, () -> 0, shafts, () -> 0));
        list.end();
    }

    /** For drawing the world, shifted by a part of a pixel if its frames are blended. */
    private void uploadShifted(FrameSnapshot view) {
        if (rehearses) frameUniforms.upload(view);
        else           smoothing.upload(view, frameUniforms, world.getWidth(), world.getHeight());
    }

    private void prepare(List<RenderFeature> features, RenderFrame frame) {
        for (int i = 0; i < features.size(); i++) {
            try (Profiler.Scope f = timer.scope(name(features.get(i)))) {
                features.get(i).prepare(frame);
            }
        }
    }

    /** Draws the shadows that the solid world needs as it is by now, and the panorama, which has them too, and makes ready to go on with that world. */
    private void castShadows(FrameSnapshot view, List<RenderFeature> features, RenderFrame frame) {
        boolean all = false;
        for (int i = 0; i < features.size(); i++) all |= features.get(i).needsAllShadows();
        try (Profiler.Scope s = timer.scope("shadows")) {
            shadows.begin(all);
            try (Profiler.Scope f = timer.scope("marks")) {
                for (int i = 0; i < features.size(); i++) if (features.get(i).stage() == RenderStage.SHADED) features.get(i).place(frame);
                shadows.mark(world.copyDepth(), world.getWidth(), world.getHeight(), true);
            }
            // It looks all round, and not only where the camera does.
            try (Profiler.Scope p = timer.scope("marks of the panorama")) {
                panorama.mark(view, features, frameUniforms, timer, shadows);
            }
            shadows.draw(view, features, frameUniforms, timer);
        }
        try (Profiler.Scope s = timer.scope("panorama")) {
            panorama.draw(view, features, frameUniforms, timer);
        }
        uploadShifted(view);
        light.goOn();
        glViewport(0, 0, world.getWidth(), world.getHeight());
    }

    /**
     * Has every feature write its lists. Several threads work them out, this one among them, but only this one makes room in the list. As the
     * shadows come first here, their records lie together, whenever they are drawn.
     */
    private void fill(List<RenderFeature> features, RenderFrame frame) {
        listings.clear();
        for (int layer = 0; layer < ShadowFrame.LAYERS; layer++) {
            ShadowFrame shadow = shadows.due(layer);
            if (shadow != null) for (RenderFeature feature : features) add(feature.shadowListing(shadow));
        }
        if (panorama.due() != null) for (RenderFeature feature : features) add(feature.panoramaListing(panorama.due()));
        for (RenderFeature feature : features) add(feature.listing(frame));

        // Or the frame would wait for a long one that was begun last.
        longestFirst.clear();
        longestFirst.addAll(listings);
        longestFirst.sort((a, b) -> Long.compare(b.took, a.took));

        helpers.run(() -> { }, longestFirst, Listing::name, Renderer::pick);
        for (Listing listing : listings) listing.reserve(list);
        helpers.run(() -> { }, longestFirst, Listing::name, Listing::write);
    }

    private void add(Listing listing) {
        if (listing != null) listings.add(listing);
    }

    private static void pick(Listing listing) {
        long since = System.nanoTime();
        listing.pick();
        listing.took = System.nanoTime() - since;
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
        bloom.resize();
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
