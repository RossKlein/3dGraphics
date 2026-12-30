package Ross.Modules.scene;

import Ross.Modules.Job;
import Ross.Modules.JobGroup;
import Ross.Modules.JobScheduler;
import Ross.Modules.LoadRecipe;
import Ross.Modules.config.LiveSettings;
import Ross.Modules.math.Vec3f;
import Ross.Modules.physics.Colliders;
import Ross.Modules.physics.PhysicsFeature;
import Ross.Modules.profile.Profiler;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.PostProcessPass;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.view.Sequence;
import Ross.Modules.view.Tick;
import Ross.Modules.view.WorldView;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A running {@link SceneDefinition} and everything it owns: camera and clock, features, jobs and GPU objects.
 *
 * <p>The thread that runs the {@link SceneManager} creates, loads and updates a scene. The GL thread draws it through
 * {@link #renderers()} and {@link #postPasses()} and frees it.
 */
public final class Scene {

    private final String       name;
    private final JobScheduler scheduler;
    private final WorldView    view;
    private final JobGroup     group;

    /** Touched by the GL thread only. */
    private final GpuScope gpu = new GpuScope();

    private final List<SceneFeature>    features;
    /** The last of the features if anything in the world can be touched, or null. */
    private final Colliders             colliders;
    private final List<RenderFeature>   renderers;
    private final List<PostProcessPass> postPasses;

    /** Every job that must be DONE before the world can be shown. */
    private final List<Job> pending = new ArrayList<>();

    private boolean loadThrew;

    private final SceneDefinition definition;

    /** Its sequence, or null, and whether that is wanted. */
    private final Staged staged;
    private boolean      getsReady;

    /**
     * Frames that are drawn of a sequence without being shown, before it follows another one. The first frame of a world, and the first from a
     * new place, take many times as long as others: all the ground there goes to the graphics card, and much of the program runs for the
     * first time.
     */
    private static final int REHEARSALS = 12;
    /** Seconds before the end of a sequence that another one follows from which the card is kept busy. It covers the rehearsals too. */
    private static final double WAKES = 4;

    /** How many there have been. Counted by the GL thread, only while it is offered them. */
    private volatile int rehearsed;

    /** The recipe's preparing step, or null if it has none or loading has not started. */
    private LoadRecipe.Handle<SceneDefinition> preparing;

    private final int pictureHeight;

    /**
     * @param overlayRenderers already initialised; drawn after the world's own, and not freed with it
     * @param pictureHeight    see {@link FeatureLoader#pictureHeight}
     */
    Scene(SceneDefinition definition, LiveSettings settings, JobScheduler scheduler,
          List<RenderFeature> overlayRenderers, int pictureHeight) {
        this.pictureHeight = pictureHeight;
        this.name       = definition.name();
        this.scheduler  = scheduler;
        this.view       = new WorldView(definition.config(), settings.now(), definition.movement().apply(settings));
        this.group      = new JobGroup(name);
        this.definition = definition;
        // A recipe that is still to be prepared is never drawn, so nothing of it is built.
        boolean complete = definition.prepare() == null;
        List<SceneFeature> all = new ArrayList<>(complete ? definition.features().get() : List.of());
        List<PhysicsFeature<?>> touched = new ArrayList<>();
        for (SceneFeature feature : all) {
            PhysicsFeature<?> physics = feature.physics();
            if (physics != null) touched.add(physics);
        }
        this.colliders  = touched.isEmpty() ? null : new Colliders(touched);
        if (colliders != null) {
            all.add(colliders);
            view.keepOutOf(colliders);
        }
        this.features   = List.copyOf(all);
        this.postPasses = complete ? List.copyOf(definition.postPasses().get()) : List.of();

        List<RenderFeature> drawn = new ArrayList<>();
        for (SceneFeature feature : features) {
            RenderFeature renderer = feature.renderer();
            if (renderer != null) drawn.add(renderer);
        }
        drawn.addAll(overlayRenderers);
        this.renderers = List.copyOf(drawn);
        this.staged    = features.stream().map(SceneFeature::staged).filter(Objects::nonNull).findFirst().orElse(null);
    }

    public String name() { return name; }

    public WorldView view() { return view; }

    /** Whether it was made by this recipe, or by another one for the same world. */
    boolean isOf(SceneDefinition world) { return name.equals(world.name()) && definition.config().seed() == world.config().seed(); }

    /** Whether it is not to be shown before that world is ready. */
    boolean waitsForNext() { return leadsOn() && definition.nextFirst(); }

    /** Whether another world follows this one by itself. */
    public boolean leadsOn() { return definition.next() != null; }

    /** Whether that is due: its sequence is over, and nobody holds it. */
    boolean isOver() {
        Sequence sequence = view.sequence();
        return leadsOn() && sequence != null && sequence.hasEnded() && !view.clock().isPaused();
    }

    /** Has its sequence, if it has one, come to rest before its end for as long as {@code waits}. */
    void holdUp(boolean waits) { if (view.sequence() != null) view.sequence().setWaits(waits); }

    /** Whether late frames would not be seen now. */
    boolean isQuiet() { return view.sequence() != null && view.sequence().isQuiet(); }

    /**
     * Whether the graphics card is to be kept busy, as a world follows soon that is much more work for it. It saves power while it has little to
     * do, and then takes a quarter of a second to get up to speed.
     */
    boolean wakesCard() { return leadsOn() && view.sequence() != null && !isHeldUp() && view.sequence().left() < WAKES; }

    /** Whether it stands still because of that. */
    boolean isHeldUp() { return view.sequence() != null && view.sequence().isWaiting(); }

    /** The world to get ready while this one is shown, or null. */
    SceneDefinition next() { return definition.next() == null ? null : definition.next().get(); }

    /** The world's renderers, then the overlays'. */
    public List<RenderFeature> renderers() { return renderers; }

    public List<PostProcessPass> postPasses() { return postPasses; }

    /** What the land at a place is called, or null if no feature knows. */
    public String landAt(Vec3f place) {
        for (SceneFeature feature : features) {
            String land = feature.landAt(place);
            if (land != null) return land;
        }
        return null;
    }

    // ---- Loading ----------------------------------------------------------

    /** Queues everything the world needs before it can be shown. Never throws. */
    void startLoading() {
        try {
            if (definition.prepare() != null) {
                preparing = LoadRecipe.cpu(name + ":prepare", cancelled -> definition.prepare().apply(cancelled))
                        .group(group)
                        .submit(scheduler);
                pending.add(preparing.lastJob());
                return;
            }
            for (SceneFeature feature : features) {
                RenderFeature renderer = feature.renderer();
                Job ready = null;
                if (renderer != null) ready = submitInit(renderer, () -> renderer.init(gpu));
                feature.load(new FeatureLoader(scheduler, group, ready, pending, pictureHeight));
            }
            for (PostProcessPass pass : postPasses) {
                submitInit(pass, () -> pass.init(gpu));
            }
        } catch (Throwable t) {
            // This may be the update thread, which has to outlive a world that cannot be loaded.
            loadThrew = true;
            System.err.println("[Scene] Uncaught exception while loading '" + name + "': " + t);
            t.printStackTrace(System.err);
        }
    }

    private Job submitInit(Object target, Runnable init) {
        Job job = new Job() {
            @Override public void code() { init.run(); }
        };
        job.name     = name + ":" + target.getClass().getSimpleName();
        job.glThread = true;
        job.group    = group;
        pending.add(job);
        scheduler.submit(job);
        return job;
    }

    /** The recipe to load in place of this scene, or null if this is not a preparing scene or it has not finished. */
    SceneDefinition prepared() {
        return preparing == null ? null : preparing.result();
    }

    boolean isReady() {
        // A preparing scene has nothing to show: it is replaced, never made active.
        if (loadThrew || preparing != null) return false;
        for (Job job : pending) {
            if (!job.isComplete()) return false;
        }
        return true;
    }

    /** How much of the loading is done, from 0 to 1, counted in jobs and so only a rough guide to time. */
    float progress() {
        if (pending.isEmpty()) return 1f;
        int done = 0;
        for (Job job : pending) {
            if (job.isComplete()) done++;
        }
        return (float) done / pending.size();
    }

    /** True once the world can no longer become ready. */
    boolean hasFailed() {
        if (loadThrew) return true;
        for (Job job : pending) {
            Job.Status status = job.getStatus();
            if (status.isFinished() && status != Job.Status.DONE) return true;
        }
        return false;
    }

    /** True if something threw, as opposed to the loading only having been cancelled. */
    boolean hasError() {
        return loadThrew || anyFailed(pending);
    }

    /** Looks at dependencies too: a failed load step leaves its upload merely CANCELLED. */
    private static boolean anyFailed(List<Job> jobs) {
        for (Job job : jobs) {
            if (job.getStatus() == Job.Status.FAILED || anyFailed(job.dependsOn)) return true;
        }
        return false;
    }

    // ---- Its sequence -----------------------------------------------------

    /** Has it load what its sequence takes, from the next {@link #update} on. */
    void getReadyToPlay() {
        getsReady = true;
        rehearsed = 0;    // the camera may have been anywhere since
    }

    boolean getsReadyToPlay() { return getsReady; }

    /** 0 to 1. A world without a sequence has nothing to get ready. */
    float readyToPlay() { return staged == null ? 1 : staged.ready(); }

    /** What to draw next without showing it. */
    FrameSnapshot rehearsal(float aspect) { return staged.rehearse(view, (double) Math.min(rehearsed, REHEARSALS - 1) / REHEARSALS, aspect); }

    boolean isRehearsed() { return staged == null || rehearsed >= REHEARSALS; }

    /** GL thread, after each. */
    void countRehearsal() { rehearsed++; }

    boolean cannotPlay() { return staged != null && staged.failed(); }

    /** Plays it from its beginning, if it has one, see {@link Staged#begin}. */
    void play(boolean moving) { if (staged != null) staged.begin(view, moving); }

    // ---- Running ----------------------------------------------------------

    /** The jobs of this tick, which join the world's group so that unloading it covers them. */
    List<Job> update(Tick tick) {
        List<Job> jobs = new ArrayList<>();
        if (getsReady && staged != null) jobs.addAll(staged.getReady());
        for (Job job : jobs) job.group = group;
        for (SceneFeature feature : features) {
            try (Profiler.Scope s = Profiler.scope(feature.getClass().getSimpleName())) {
                for (Job job : feature.update(tick)) {
                    if (job.group == null) job.group = group;
                    jobs.add(job);
                }
            }
        }
        return jobs;
    }

    // ---- Unloading --------------------------------------------------------

    /**
     * Cancels the world's jobs and, once none is in flight, frees its GPU objects and colliders. GL thread only. Never blocks,
     * because queued GL jobs of a cancelled group only leave when this same thread drains them.
     *
     * @return false if a job is still in flight, so this has to be called again
     */
    boolean tryFree() {
        group.cancel();
        if (group.inFlight() > 0) return false;
        gpu.free();
        if (colliders != null) colliders.close();
        return true;
    }
}
