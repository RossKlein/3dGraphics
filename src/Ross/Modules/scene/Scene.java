package Ross.Modules.scene;

import Ross.Modules.Job;
import Ross.Modules.JobGroup;
import Ross.Modules.JobScheduler;
import Ross.Modules.LoadRecipe;
import Ross.Modules.config.LiveSettings;
import Ross.Modules.math.Vec3f;
import Ross.Modules.profile.Profiler;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.PostProcessPass;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.view.Tick;
import Ross.Modules.view.WorldView;

import java.util.ArrayList;
import java.util.List;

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
    private final List<RenderFeature>   renderers;
    private final List<PostProcessPass> postPasses;

    /** Every job that must be DONE before the world can be shown. */
    private final List<Job> pending = new ArrayList<>();

    private boolean loadThrew;

    private final SceneDefinition definition;

    /** The recipe's preparing step, or null if it has none or loading has not started. */
    private LoadRecipe.Handle<SceneDefinition> preparing;

    /** @param overlayRenderers already initialised; drawn after the world's own, and not freed with it */
    Scene(SceneDefinition definition, LiveSettings settings, JobScheduler scheduler,
          List<RenderFeature> overlayRenderers) {
        this.name       = definition.name();
        this.scheduler  = scheduler;
        this.view       = new WorldView(definition.config(), settings.now(), definition.movement().apply(settings));
        this.group      = new JobGroup(name);
        this.definition = definition;
        // A recipe that is still to be prepared is never drawn, so nothing of it is built.
        boolean complete = definition.prepare() == null;
        this.features   = complete ? List.copyOf(definition.features().get()) : List.of();
        this.postPasses = complete ? List.copyOf(definition.postPasses().get()) : List.of();

        List<RenderFeature> drawn = new ArrayList<>();
        for (SceneFeature feature : features) {
            RenderFeature renderer = feature.renderer();
            if (renderer != null) drawn.add(renderer);
        }
        drawn.addAll(overlayRenderers);
        this.renderers = List.copyOf(drawn);
    }

    public String name() { return name; }

    public WorldView view() { return view; }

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
                feature.load(new FeatureLoader(scheduler, group, ready, pending));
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

    // ---- Running ----------------------------------------------------------

    /** The jobs of this tick, which join the world's group so that unloading it covers them. */
    List<Job> update(Tick tick) {
        List<Job> jobs = new ArrayList<>();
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
     * Cancels the world's jobs and, once none is in flight, frees its GPU objects. GL thread only. Never blocks,
     * because queued GL jobs of a cancelled group only leave when this same thread drains them.
     *
     * @return false if a job is still in flight, so this has to be called again
     */
    boolean tryFree() {
        group.cancel();
        if (group.inFlight() > 0) return false;
        gpu.free();
        return true;
    }
}
