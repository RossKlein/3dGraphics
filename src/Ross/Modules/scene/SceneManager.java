package Ross.Modules.scene;

import Ross.Modules.Job;
import Ross.Modules.JobScheduler;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputState;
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
 * it takes over and the old one is freed.
 *
 * <p>Overlays are features that stay when the world changes, such as a HUD.
 */
public final class SceneManager {

    /** What to draw: a scene and the view of it from the same tick. */
    public record Drawn(Scene scene, FrameSnapshot view) { }

    /** A world being loaded in the background. {@code progress} goes from 0 to 1. */
    public record Loading(String name, float progress) { }

    private final JobScheduler scheduler;
    private final UserSettings settings;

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

    /** Scenes that are no longer wanted, waiting for the GL thread to free them. */
    private final Queue<Scene> retired = new ConcurrentLinkedQueue<>();

    public SceneManager(JobScheduler scheduler, UserSettings settings) {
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
     * Initialises the overlays and loads the requested world, returning once it is being shown. GL thread only, before
     * the update thread exists.
     *
     * @param aspect window width / height
     * @throws IllegalStateException if no world was requested or it cannot be loaded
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

        Scene scene = load(world);
        while (!scene.isReady()) {
            if (scene.hasFailed()) {
                throw new IllegalStateException("Could not load world '" + scene.name() + "'");
            }
            // No frames are being drawn yet, so uploads need no budget.
            if (scheduler.drainGl(Double.MAX_VALUE) == 0) pause(scene);
        }
        active = scene;
        drawn  = new Drawn(scene, scene.view().snapshot(aspect));
    }

    private static void pause(Scene scene) {
        try {
            Thread.sleep(1);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while loading world '" + scene.name() + "'", e);
        }
    }

    /**
     * One tick. Update thread only.
     *
     * @param seconds time since the previous tick
     * @param aspect  window width / height
     */
    public void update(InputState input, double seconds, float aspect) {
        SceneDefinition world = requested.getAndSet(null);
        if (world != null) {
            if (loading != null) retired.add(loading);    // never drawn, so it can go at once
            loading = null;
            try {
                loading = load(world);
            } catch (RuntimeException e) {
                // From one of the recipe's own functions. This thread has to outlive it.
                System.err.println("[Scene] Could not create world '" + world.name() + "': " + e);
                e.printStackTrace(System.err);
            }
        }

        Scene replaced = null;
        if (loading != null) {
            if (loading.isReady()) {
                replaced = active;
                active   = loading;
                loading  = null;
            } else if (loading.hasFailed()) {
                if (loading.hasError()) {
                    System.err.println("[Scene] Could not load world '" + loading.name()
                            + "'; staying in '" + active.name() + "'");
                }
                retired.add(loading);
                loading = null;
            }
        }

        Tick tick = active.view().advance(input, seconds);
        List<Job> jobs = new ArrayList<>();
        for (SceneFeature overlay : overlays) jobs.addAll(overlay.update(tick));
        jobs.addAll(active.update(tick));
        scheduler.runAndWait(jobs);

        // After the jobs, so a frame never sees a tick that is still being worked on.
        drawn = new Drawn(active, active.view().snapshot(aspect));

        // Only now: freeRetired runs before the frame reads drawn, so a scene it finds here must already be gone from
        // drawn. Retired any earlier, the old scene could be freed and then drawn by that same frame.
        if (replaced != null) retired.add(replaced);

        // With drawn, so the news that a load has ended does not arrive before the world it loaded.
        progress = loading == null ? null : new Loading(loading.name(), loading.progress());
    }

    private Scene load(SceneDefinition world) {
        Scene scene = new Scene(world, settings, scheduler, overlayRenderers);
        scene.startLoading();
        return scene;
    }

    /** Frees retired scenes whose jobs have ended, keeping the rest for later. GL thread only, once per frame. */
    public void freeRetired() {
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
