package Ross.Modules.scene;

import Ross.Modules.Job;
import Ross.Modules.JobScheduler;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.LiveSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.input.MouseTravel;
import Ross.Modules.profile.Profiler;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.view.Tick;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Which world is running. A requested world loads in the background while the current one carries on; once it is ready
 * it takes over and the old one is freed. Until the first world is ready, an empty one stands in for it.
 *
 * <p>Overlays are features that stay when the world changes, such as a HUD.
 */
public final class SceneManager {

    /** What to draw: a scene and the view of it from the same tick, with the mouse as that tick knew it. */
    public record Drawn(Scene scene, FrameSnapshot view, MouseTravel mouse) {

        /** The view with what the mouse has moved since the tick. */
        public FrameSnapshot view(MouseTravel now) {
            return scene.view().look(view, now.rightSince(mouse), now.downSince(mouse));
        }
    }

    /** A world being loaded in the background. {@code progress} goes from 0 to 1. */
    public record Loading(String name, float progress) { }

    /** Name of the empty world that is shown until the first one has loaded. */
    public static final String EMPTY = "empty";

    private static final SceneDefinition EMPTY_WORLD = new SceneDefinition(
            EMPTY,
            SceneConfig.OVERWORLD,      // nothing in it reads the values
            settings -> (camera, input, seconds) -> camera,
            () -> List.of(SceneFeature.drawing(new Backdrop())),
            List::of);

    private final JobScheduler scheduler;
    private final LiveSettings settings;

    private final List<SceneFeature>  overlays         = new ArrayList<>();
    private final List<RenderFeature> overlayRenderers = new ArrayList<>();

    /** Holds what the overlays create, which lives as long as the engine. */
    private final GpuScope overlayGpu = new GpuScope();

    private final AtomicReference<SceneDefinition> requested = new AtomicReference<>();

    // Owned by the GL thread during start, by the update thread from then on.
    private Scene active;
    private Scene loading;

    private volatile Drawn   drawn;
    private volatile Loading progress;

    /** Why there will never be a world, once the first one could not be loaded. */
    private volatile String fatal;

    /** Scenes that are no longer wanted, waiting for the GL thread to free them. */
    private final Queue<Scene> retired = new ConcurrentLinkedQueue<>();

    public SceneManager(JobScheduler scheduler, LiveSettings settings) {
        this.scheduler = scheduler;
        this.settings  = settings;
    }

    /** Only before {@link #start}. The overlay's {@link SceneFeature#load} is not supported and never called. */
    public void addOverlay(SceneFeature overlay) {
        overlays.add(overlay);
    }

    /** Asks for a world to be loaded and shown. From any thread; the newest request wins. */
    public void request(SceneDefinition world) {
        requested.set(world);
    }

    /**
     * Initialises the overlays and begins loading the requested world, without waiting for it: {@link #drawn} shows
     * the empty world until {@link #update} finds it ready. A world that needs nothing but its GL objects is shown at
     * once. GL thread only, before the update thread exists.
     *
     * @param aspect window width / height
     * @throws IllegalStateException if no world was requested or it has already failed
     */
    public void start(float aspect) {
        SceneDefinition world = requested.getAndSet(null);
        if (world == null) throw new IllegalStateException("No world was requested");

        for (SceneFeature overlay : overlays) {
            RenderFeature renderer = overlay.renderer();
            if (renderer == null) continue;
            renderer.init(overlayGpu);
            overlayRenderers.add(renderer);
        }

        active  = load(EMPTY_WORLD);
        loading = load(world);
        // No frames are being drawn yet, so uploads need no budget.
        scheduler.drainGl(Double.MAX_VALUE);
        if (!active.isReady() || loading.hasFailed()) {
            throw new IllegalStateException("Could not load world '" + world.name() + "'");
        }
        if (loading.isReady()) {
            retired.add(active);
            active  = loading;
            loading = null;
        }
        drawn    = new Drawn(active, active.view().snapshot(aspect), MouseTravel.NONE);
        progress = loading == null ? null : new Loading(loading.name(), 0f);
    }

    /**
     * One tick. Update thread only.
     *
     * @param seconds time since the previous tick
     * @param aspect  window width / height
     */
    public void update(InputState input, double seconds, float aspect) {
        SceneDefinition world = requested.getAndSet(null);
        if (world != null) replaceLoading(world);
        SceneDefinition prepared = loading == null ? null : loading.prepared();
        if (prepared != null) replaceLoading(prepared);

        Scene replaced = null;
        if (loading != null) {
            if (loading.isReady()) {
                replaced = active;
                active   = loading;
                loading  = null;
            } else if (loading.hasFailed()) {
                if (loading.hasError()) failed(loading.name());
                retired.add(loading);
                loading = null;
            }
        }

        Tick tick = active.view().advance(input, seconds);
        List<Job> jobs = new ArrayList<>();
        for (SceneFeature overlay : overlays) jobs.addAll(overlay.update(tick));
        jobs.addAll(active.update(tick));
        try (Profiler.Scope s = Profiler.scope("jobs")) {
            scheduler.runAndWait(jobs);
        }

        // After the jobs, so a frame never sees a tick that is still being worked on.
        drawn = new Drawn(active, active.view().snapshot(aspect), input.mouse());

        // Only now: freeRetired runs before the frame reads drawn, so a scene it finds here must already be gone from
        // drawn. Retired any earlier, the old scene could be freed and then drawn by that same frame.
        if (replaced != null) retired.add(replaced);

        // With drawn, so the news that a load has ended does not arrive before the world it loaded.
        progress = loading == null ? null : new Loading(loading.name(), loading.progress());
    }

    /** Drops what is loading, if anything, and begins to load {@code world}. */
    private void replaceLoading(SceneDefinition world) {
        if (loading != null) retired.add(loading);    // never drawn, so it can go at once
        loading = null;
        try {
            loading = load(world);
        } catch (RuntimeException e) {
            // From one of the recipe's own functions. This thread has to outlive it.
            System.err.println("[Scene] Could not create world '" + world.name() + "': " + e);
            e.printStackTrace(System.err);
            failed(world.name());
        }
    }

    /** With no world to stay in, the failure is left for the GL thread to end the program with. */
    private void failed(String name) {
        if (active.name().equals(EMPTY)) {
            fatal = "Could not load world '" + name + "'";
        } else {
            System.err.println("[Scene] Could not load world '" + name + "'; staying in '" + active.name() + "'");
        }
    }

    private Scene load(SceneDefinition world) {
        Scene scene = new Scene(world, settings, scheduler, overlayRenderers);
        scene.startLoading();
        return scene;
    }

    /**
     * Frees retired scenes whose jobs have ended, keeping the rest for later. GL thread only, once per frame.
     *
     * @throws IllegalStateException if the first world could not be loaded, so that there is nothing to show
     */
    public void freeRetired() {
        if (fatal != null) throw new IllegalStateException(fatal);
        retired.removeIf(Scene::tryFree);
    }

    /** The scene and view of the newest tick, or null before {@link #start}. From any thread. */
    public Drawn drawn() {
        return drawn;
    }

    /** The world being loaded in the background as of the newest tick, or null. From any thread. */
    public Loading loading() {
        return progress;
    }
}
