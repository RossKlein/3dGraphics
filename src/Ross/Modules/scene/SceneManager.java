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
import Ross.Modules.view.Trail;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;

/**
 * Which world is running. A requested world loads in the background while the current one carries on; once it is ready
 * it takes over and the old one is freed. Until the first world is ready, an empty one stands in for it.
 *
 * <p>A world may have a sequence, see {@link Staged}. To {@link #play} it, nothing is loaded again that is there: the world goes on while it
 * adds what is missing. If another world is shown that this one is to follow, it gets ready behind that, and plays once that is over.
 *
 * <p>Overlays are features that stay when the world changes, such as a HUD.
 */
public final class SceneManager {

    /** What to draw: a scene and the view of it from the same tick, with the mouse as that tick knew it and the way the camera has come. */
    public record Drawn(Scene scene, FrameSnapshot view, Trail trail, MouseTravel mouse) {

        /** The view with what the mouse has moved since the tick, from where the camera is between ticks. */
        public FrameSnapshot view(MouseTravel now) {
            return scene.view().look(view, trail, System.nanoTime(), now.rightSince(mouse), now.downSince(mouse));
        }
    }

    /**
     * A world being loaded in the background. {@code progress} goes from 0 to 1.
     *
     * @param sequence whether it is what its sequence takes that is loaded, and not the world itself
     */
    public record Loading(String name, float progress, boolean sequence) { }

    /** A frame of a world that is to follow, to be drawn without being shown, see {@link Scene#rehearsal}. GL thread. */
    public record Rehearsal(Scene scene, FrameSnapshot view) {
        /** Call once it is drawn. */
        public void done() { scene.countRehearsal(); }
    }

    /** What was asked for: a world, or its sequence. */
    private record Request(SceneDefinition world, boolean plays) { }

    /** Name of the empty world that is shown until the first one has loaded. */
    public static final String EMPTY = "empty";

    private static final SceneDefinition EMPTY_WORLD = new SceneDefinition(
            EMPTY,
            SceneConfig.OVERWORLD,      // nothing in it reads the values
            settings -> (camera, input, seconds, in) -> camera,
            () -> List.of(SceneFeature.drawing(new Backdrop())),
            List::of);

    private final JobScheduler scheduler;
    private final LiveSettings settings;

    private IntSupplier pictureHeight = () -> 1080;

    private final List<SceneFeature>  overlays         = new ArrayList<>();
    private final List<RenderFeature> overlayRenderers = new ArrayList<>();

    /** Holds what the overlays create, which lives as long as the engine. */
    private final GpuScope overlayGpu = new GpuScope();

    private final AtomicReference<Request> requested = new AtomicReference<>();

    // Owned by the GL thread during start, by the update thread from then on.
    private Scene active;
    private Scene loading;
    /** The world that is to follow the active one, loaded or being loaded, or null. */
    private Scene behind;
    /** Whether the active world is to play its sequence as soon as that is ready. */
    private boolean playsSoon;

    private volatile Drawn     drawn;
    private volatile Rehearsal rehearsal;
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

    /** Only before {@link #start}. @param height gives {@link FeatureLoader#pictureHeight}, to any thread */
    public void setPictureHeight(IntSupplier height) { pictureHeight = height; }

    /** Asks for a world to be loaded and shown. From any thread; the newest request wins. */
    public void request(SceneDefinition world) {
        requested.set(new Request(world, false));
    }

    /**
     * Asks for the sequence of a world to be played from its beginning. If that world is there it is not loaded again. From any thread; the
     * newest request wins.
     */
    public void play(SceneDefinition world) {
        requested.set(new Request(world, true));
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
        Request first = requested.getAndSet(null);
        if (first == null) throw new IllegalStateException("No world was requested");
        SceneDefinition world = first.world();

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
            Scene empty = active;
            active  = loading;
            loading = null;
            retired.add(lookAhead(empty));
        }
        drawn    = new Drawn(active, active.view().snapshot(aspect), active.view().trail(), MouseTravel.NONE);
        progress = loading == null ? null : new Loading(loading.name(), 0f, false);
    }

    /**
     * One tick. Update thread only.
     *
     * @param seconds time since the previous tick
     * @param aspect  window width / height
     */
    public void update(InputState input, double seconds, float aspect) {
        Request request = requested.getAndSet(null);
        if (request != null) answer(request);
        SceneDefinition prepared = loading == null ? null : loading.prepared();
        if (prepared != null) replaceLoading(prepared, loading.getsReadyToPlay());

        if (loading == null && active.isOver() && canFollow()) {
            loading = behind;
            behind  = null;
        }
        Scene   replaced = null;
        boolean moving   = false;
        if (loading != null) {
            if (loading.hasFailed() || loading.cannotPlay()) {
                if (loading.hasError() || loading.cannotPlay()) failed(loading.name());
                retired.add(loading);
                loading = null;
            } else if (loading.waitsForNext() && nextOf(loading) == null) {
                // What it leads to could not be loaded, which has been said.
                retired.add(loading);
                loading = null;
            } else if (canTakeOver(loading) && (!loading.waitsForNext() || canTakeOver(nextOf(loading)))) {
                replaced  = active;
                moving    = active.leadsOn();
                active    = loading;
                loading   = null;
                playsSoon = active.getsReadyToPlay();
                if (playsSoon) active.view().clock().setPaused(false);    // as it was when it was last shown
                replaced  = lookAhead(replaced);
            }
        }
        followUp();
        if (playsSoon && (active.cannotPlay() || active.readyToPlay() >= 1)) {
            if (active.cannotPlay()) System.err.println("[Scene] World '" + active.name() + "' cannot play its sequence");
            else active.play(moving);
            playsSoon = false;
        }

        if (active.leadsOn()) active.holdUp(!canFollow());
        Tick tick = active.view().advance(input, seconds);
        List<Job> jobs = new ArrayList<>();
        // Those that are not shown only go on with what their sequences take.
        for (Scene hidden : new Scene[] {loading, behind}) {
            if (hidden != null && hidden.getsReadyToPlay() && hidden.isReady()) jobs.addAll(hidden.update(hidden.view().still(input)));
        }
        for (SceneFeature overlay : overlays) jobs.addAll(overlay.update(tick));
        jobs.addAll(active.update(tick));
        try (Profiler.Scope s = Profiler.scope("jobs")) {
            scheduler.runAndWait(jobs);
        }

        // After the jobs, so a frame never sees a tick that is still being worked on.
        drawn = new Drawn(active, active.view().snapshot(aspect), active.view().trail(), input.mouse());

        rehearsal = behind != null && canTakeOver(behind) && !behind.isRehearsed() && active.isQuiet()
                ? new Rehearsal(behind, behind.rehearsal(aspect)) : null;

        // Only now: freeRetired runs before the frame reads drawn, so a scene it finds here must already be gone from
        // drawn. Retired any earlier, the old scene could be freed and then drawn by that same frame.
        if (replaced != null) retired.add(replaced);

        // With drawn, so the news that a load has ended does not arrive before the world it loaded.
        Scene next = loading != null && loading.waitsForNext() ? nextOf(loading) : null;
        progress = next != null ? new Loading(next.name(), next == active ? next.readyToPlay() : progress(next), true)
                 : loading != null ? new Loading(loading.name(), progress(loading), false)
                 : playsSoon ? new Loading(active.name(), active.readyToPlay(), true)
                 : behind != null && active.isHeldUp() ? new Loading(behind.name(), progress(behind), true) : null;
    }

    /** Whether the world that is to follow can do so without a hitch. */
    private boolean canFollow() { return behind != null && canTakeOver(behind) && behind.isRehearsed(); }

    private static boolean canTakeOver(Scene scene) {
        return scene.isReady() && (!scene.getsReadyToPlay() || scene.readyToPlay() >= 1);
    }

    /** The world and what its sequence takes, if that is wanted, count for a half each. */
    private static float progress(Scene scene) {
        return scene.getsReadyToPlay() ? (scene.progress() + (scene.isReady() ? scene.readyToPlay() : 0)) / 2 : scene.progress();
    }

    private void answer(Request request) {
        SceneDefinition world = request.world();
        rehearsal = null;    // what it is of may be dropped
        playsSoon = false;
        if (request.plays() && active.isOf(world)) {
            if (loading != null) retired.add(loading);
            loading   = null;
            playsSoon = true;
            active.getReadyToPlay();
        } else if (request.plays() && loading != null && loading.isOf(world) && loading.getsReadyToPlay()) {
            // It is on its way.
        } else if (request.plays() && behind != null && behind.isOf(world)) {
            if (loading != null) retired.add(loading);
            loading = behind;
            behind  = null;
        } else {
            replaceLoading(world, request.plays());
        }
    }

    // ---- The world that is to follow ---------------------------------------

    /**
     * Begins to get ready what is to follow the world that has just become active.
     *
     * @param replaced the one that was active before
     * @return it, to be freed; or null if it is the one to follow, which then stays as it is
     */
    private Scene lookAhead(Scene replaced) {
        SceneDefinition next = active.next();
        if (behind != null && (next == null || !behind.isOf(next))) dropBehind();
        if (next == null || behind != null) return replaced;
        if (replaced.isOf(next)) {
            behind = replaced;
            behind.getReadyToPlay();
            return null;
        }
        behind = tryLoad(next, true);
        return replaced;
    }

    /** Goes on with it. If it cannot be loaded the active world does without, and it is tried again once it is asked for. */
    private void followUp() {
        if (behind == null) return;
        SceneDefinition prepared = behind.prepared();
        if (prepared != null) {
            dropBehind();
            behind = tryLoad(prepared, true);
        } else if (behind.hasFailed() || behind.cannotPlay()) {
            System.err.println("[Scene] World '" + behind.name() + "' cannot follow '" + active.name() + "', which stays");
            dropBehind();
        }
    }

    private void dropBehind() {
        rehearsal = null;    // before it can be freed
        retired.add(behind);
        behind = null;
    }

    // ---- Loading ----------------------------------------------------------

    /** Drops what is loading, if anything, and begins to load {@code world}, and what its sequence takes if that is to be played. */
    private void replaceLoading(SceneDefinition world, boolean plays) {
        if (loading != null) retired.add(loading);    // never drawn, so it can go at once
        loading = tryLoad(world, plays);
        if (loading == null || !loading.waitsForNext() || nextOf(loading) != null) return;
        if (behind != null) dropBehind();
        behind = tryLoad(loading.next(), true);
    }

    /** The world that is to follow one that is not shown yet, if it is there or on its way: the active one or that behind it. Has it get ready. */
    private Scene nextOf(Scene scene) {
        SceneDefinition next = scene.next();
        Scene           is   = active.isOf(next) ? active : behind != null && behind.isOf(next) ? behind : null;
        if (is != null && !is.getsReadyToPlay()) is.getReadyToPlay();
        return is;
    }

    /** Null if it cannot even begin. */
    private Scene tryLoad(SceneDefinition world, boolean plays) {
        try {
            Scene scene = load(world);
            if (plays) scene.getReadyToPlay();
            return scene;
        } catch (RuntimeException e) {
            // From one of the recipe's own functions. This thread has to outlive it.
            System.err.println("[Scene] Could not create world '" + world.name() + "': " + e);
            e.printStackTrace(System.err);
            failed(world.name());
            return null;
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
        Scene scene = new Scene(world, settings, scheduler, overlayRenderers, pictureHeight.getAsInt());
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

    /** Whether to draw as many frames as can be, whatever their limit, see {@link Scene#wakesCard}. From any thread. */
    public boolean wakesCard() { return drawn.scene().wakesCard(); }

    /** What to draw before the frame without showing it, or null. GL thread, after {@link #freeRetired}. */
    public Rehearsal rehearsal() { return rehearsal; }

    /** The world being loaded in the background as of the newest tick, or null. From any thread. */
    public Loading loading() {
        return progress;
    }
}
