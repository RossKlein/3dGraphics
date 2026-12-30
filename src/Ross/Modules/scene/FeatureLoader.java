package Ross.Modules.scene;

import Ross.Modules.Job;
import Ross.Modules.JobGroup;
import Ross.Modules.JobScheduler;
import Ross.Modules.LoadRecipe;

import java.util.List;
import java.util.function.Consumer;

/** What a {@link SceneFeature} uses to ask for the data its world needs before it can be shown. */
public final class FeatureLoader {

    private final JobScheduler scheduler;
    private final JobGroup     group;
    private final Job          rendererReady;
    private final List<Job>    pending;
    private final int          pictureHeight;

    /**
     * @param rendererReady the job that initialises the feature's renderer, or null if it has none
     * @param pending       receives a job for each load; the world is ready when all of them are done
     * @param pictureHeight see {@link #pictureHeight}
     */
    FeatureLoader(JobScheduler scheduler, JobGroup group, Job rendererReady, List<Job> pending, int pictureHeight) {
        this.scheduler     = scheduler;
        this.group         = group;
        this.rendererReady = rendererReady;
        this.pending       = pending;
        this.pictureHeight = pictureHeight;
    }

    /** Pixels that the world is drawn with from the top to the bottom, as of now, so that nothing finer is loaded than can be seen. */
    public int pictureHeight() { return pictureHeight; }

    /**
     * Runs {@code load} on a worker, then {@code upload} with its result on the GL thread, once the feature's renderer
     * is initialised. If the world is dropped meanwhile the result is discarded without being freed, so it must be
     * something the garbage collector can reclaim.
     */
    public <T> void load(String name, LoadRecipe.Load<T> load, Consumer<T> upload) {
        LoadRecipe<T> recipe = LoadRecipe.cpu(name, load).group(group).thenUpload(upload);
        if (rendererReady != null) recipe.needs(rendererReady);
        pending.add(recipe.submit(scheduler).lastJob());
    }

    /** Submits jobs that must be done before the world is shown. */
    public void require(List<Job> jobs) {
        for (Job job : jobs) {
            if (job.group == null) job.group = group;
            pending.add(job);
            scheduler.submit(job);
        }
    }
}
