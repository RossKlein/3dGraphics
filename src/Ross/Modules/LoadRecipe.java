package Ross.Modules;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * A description of how to load one thing: build it on a worker, then optionally
 * hand it to OpenGL. A feature says what the steps are and never touches a
 * queue, a thread or a dependency list.
 *
 * <h3>Which thread runs what</h3>
 * <ol>
 *   <li>{@code load} (given to {@link #cpu}) runs on a worker thread in the
 *       streaming lane, so it never holds up a tick. It must not call
 *       OpenGL. It starts once every {@link #needs needed} job is DONE.</li>
 *   <li>{@code upload} (given to {@link #thenUpload}) runs on the GL thread,
 *       inside {@link JobScheduler#drainGl}, and receives what {@code load}
 *       returned. It sees everything {@code load} wrote, so neither needs
 *       locks to pass the value across.</li>
 * </ol>
 * If {@code load} throws, or a needed job fails or is cancelled, the upload is
 * skipped. A {@code null} result is legal and is still uploaded.
 *
 * <h3>Cancelling</h3>
 * {@link Handle#cancel()} cancels this recipe and nothing else: not the group,
 * not a needed job, and not other recipes, even ones sharing its
 * {@link CancelToken}. For that reason it never cancels a token you supplied;
 * each recipe has a private one for this purpose and obeys both. Cancelling
 * the supplied token or the {@link JobGroup} still cancels every recipe that
 * uses it.
 *
 * <p>A step that has not started will not start. A running {@code load} is not
 * interrupted: poll the supplier it is given and return early. Whatever it
 * returns is then dropped. A running {@code upload} runs to its end.
 *
 * <h3>Example</h3>
 * <pre>{@code
 * LoadRecipe.Handle<RockData> rocks = LoadRecipe
 *         .cpu("rocks[3,7]", cancelled -> placeRocks(tile, cancelled))   // worker
 *         .needs(terrainJob)                                             // submitted earlier
 *         .group(sceneJobs)
 *         .thenUpload(data -> instances.put(chunk, data))                // GL thread
 *         .submit(scheduler);
 * // later, if the chunk leaves range:
 * rocks.cancel();
 * }</pre>
 *
 * A recipe is built on one thread and submitted once.
 */
public final class LoadRecipe<T> {

    /** The worker-thread step. */
    public interface Load<T> {
        /**
         * @param cancelled true once the result is no longer wanted
         */
        T load(BooleanSupplier cancelled) throws Exception;
    }

    private final String    name;
    private final Load<T>   load;
    private final List<Job> needs = new ArrayList<>();
    private Job.Priority    priority = Job.Priority.NORMAL;
    private CancelToken     token;
    private JobGroup        group;
    private Consumer<T>     upload;
    private boolean         submitted;

    private LoadRecipe(String name, Load<T> load) {
        this.name = Objects.requireNonNull(name, "name");
        this.load = Objects.requireNonNull(load, "load");
    }

    // ---- Description ------------------------------------------------------

    /** Starts a recipe. The name is what the profiler shows. */
    public static <T> LoadRecipe<T> cpu(String name, Load<T> load) {
        return new LoadRecipe<>(name, load);
    }

    /**
     * Jobs that must be DONE before {@code load} runs, such as another recipe's
     * {@link Handle#lastJob()}. Submit them first: one that is never submitted
     * holds this recipe back for ever. Calls accumulate.
     */
    public LoadRecipe<T> needs(Job... jobs) {
        checkOpen();
        for (Job job : jobs) needs.add(Objects.requireNonNull(job, "needed job"));
        return this;
    }

    /** Applies to both steps. Default is {@link Job.Priority#NORMAL}. */
    public LoadRecipe<T> priority(Job.Priority p) {
        checkOpen();
        priority = Objects.requireNonNull(p, "priority");
        return this;
    }

    /** A token that may be shared, to cancel several recipes at once. */
    public LoadRecipe<T> cancelToken(CancelToken t) {
        checkOpen();
        token = t;
        return this;
    }

    /** The owner that can cancel and wait for everything it started. */
    public LoadRecipe<T> group(JobGroup g) {
        checkOpen();
        group = g;
        return this;
    }

    /** Sets the GL-thread step. Without one the result stays in the handle. */
    public LoadRecipe<T> thenUpload(Consumer<T> upload) {
        checkOpen();
        this.upload = Objects.requireNonNull(upload, "upload");
        return this;
    }

    /**
     * Starts the recipe.
     *
     * @throws IllegalStateException if it was already submitted
     */
    public Handle<T> submit(JobScheduler scheduler) {
        checkOpen();
        Objects.requireNonNull(scheduler, "scheduler");
        submitted = true;

        Handle<T> handle = new Handle<>();

        Step cpu = new CpuStep<>(handle, load);
        cpu.name       = name;
        cpu.background = true;
        cpu.dependsOn.addAll(needs);
        handle.cpuJob  = cpu;
        handle.lastJob = cpu;

        if (upload != null) {
            Step gl = new UploadStep<>(handle, upload);
            gl.name     = name + ":upload";
            gl.glThread = true;
            gl.dependsOn.add(cpu);
            handle.lastJob = gl;
        }

        configure(handle, handle.cpuJob);
        if (handle.lastJob != handle.cpuJob) configure(handle, handle.lastJob);

        // Dependency first, as dependsOn is read at submit.
        scheduler.submit(handle.cpuJob);
        if (handle.lastJob != handle.cpuJob) scheduler.submit(handle.lastJob);
        return handle;
    }

    private void configure(Handle<T> handle, Job job) {
        job.priority    = priority;
        job.cancelToken = token != null ? token : handle.own;
        job.group       = group;
    }

    private void checkOpen() {
        if (submitted) {
            throw new IllegalStateException("Recipe '" + name + "' was already submitted");
        }
    }

    // ---- Handle -----------------------------------------------------------

    /** A submitted recipe. */
    public static final class Handle<T> {

        /** Cancelled by {@link #cancel()} only, so a supplied token is left alone. */
        private final CancelToken own = new CancelToken();

        private Job cpuJob;
        private Job lastJob;

        /**
         * Passes from the worker to the GL thread and to {@link #result()}.
         * Every write is ordered by job completion: it happens in a run before
         * that run's status becomes final, so it needs no lock or volatile.
         */
        private T value;

        private Handle() { }

        public Job cpuJob() { return cpuJob; }

        /** The upload job if there is one, otherwise the cpu job. */
        public Job lastJob() { return lastJob; }

        /** True once every step has succeeded. */
        public boolean isDone() { return lastJob.isComplete(); }

        /**
         * Cancels this recipe only. Has no effect once it is done. A result
         * already waiting for upload is released when the queued upload is next
         * reached by {@link JobScheduler#drainGl}.
         */
        public void cancel() {
            own.cancel();
        }

        /**
         * What {@code load} returned: null until the cpu job is DONE, after a
         * successful upload, and if the recipe ended any other way than DONE.
         */
        public T result() {
            return cpuJob.isComplete() ? value : null;
        }
    }

    // ---- Jobs -------------------------------------------------------------

    /** A job that also obeys its recipe's private token. */
    private abstract static class Step extends Job {

        private final CancelToken own;

        Step(Handle<?> handle) {
            this.own = handle.own;
        }

        @Override
        public boolean isCancelled() {
            return own.isCancelled() || super.isCancelled();
        }
    }

    private static final class CpuStep<T> extends Step {

        private final Handle<T> handle;
        private final Load<T>   load;

        CpuStep(Handle<T> handle, Load<T> load) {
            super(handle);
            this.handle = handle;
            this.load   = load;
        }

        @Override
        public void code() {
            try {
                handle.value = load.load(this::isCancelled);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException("Load '" + name + "' failed", e);
            }
        }

        /** Without DONE no upload will take the value, so let it be collected. */
        @Override
        void onFinish(Status outcome) {
            if (outcome != Status.DONE) handle.value = null;
        }
    }

    private static final class UploadStep<T> extends Step {

        private final Handle<T>   handle;
        private final Consumer<T> upload;

        UploadStep(Handle<T> handle, Consumer<T> upload) {
            super(handle);
            this.handle = handle;
            this.upload = upload;
        }

        @Override
        public void code() {
            upload.accept(handle.value);
        }

        /** Used or not, the value is finished with; large arrays can go. */
        @Override
        void onFinish(Status outcome) {
            handle.value = null;
        }
    }
}
