package Ross.Modules;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Abstract unit of work for the engine's job system.
 *
 * <h3>Priority</h3>
 * Assign {@link #priority} before submitting. Each {@link JobScheduler} lane
 * runs CRITICAL first, IDLE last, and breaks ties by longest previous duration
 * (work-stealing heuristic).
 *
 * <h3>GL-thread pinning</h3>
 * Set {@link #glThread} = true for any job that calls OpenGL (VAO/VBO creation,
 * shader uniforms, etc.). {@link JobScheduler} puts these on its GL lane instead
 * of giving them to a worker; the GL thread runs them in
 * {@link JobScheduler#drainGl}.
 *
 * <h3>Lifecycle</h3>
 * A run goes NEW &rarr; WAITING &rarr; QUEUED &rarr; RUNNING and ends DONE,
 * FAILED or CANCELLED. A finished job may be submitted again, which starts a
 * fresh run.
 *
 * <h3>Cancellation</h3>
 * Assign a {@link CancelToken} and check {@link #isCancelled()} at safe points
 * inside {@link #code()}. A job cancelled before it starts never runs
 * {@code code()}; one cancelled while running should return early. Either way it
 * ends CANCELLED, and so does everything that {@link #dependsOn} it. Cancelling
 * a job's {@link #group} has the same effect on every job in it.
 *
 * <h3>Cross-job dependencies</h3>
 * Populate {@link #dependsOn} before submitting. The job is dispatched
 * once, when every listed job has finished, and only if all of them are DONE.
 * <pre>{@code
 * Job gen    = new ChunkGenerateJob(chunk);
 * Job upload = new ChunkUploadJob(chunk);
 * upload.glThread   = true;
 * upload.dependsOn.add(gen);
 * scheduler.submit(gen);
 * scheduler.submit(upload);   // waits until gen is DONE
 * }</pre>
 * A reused dependency must be submitted before its dependent, otherwise the
 * result of its previous run counts.
 *
 * <h3>Subtask tree (intra-job parallelism)</h3>
 * Calling {@link #addSubtask(Job)} inside {@link #code()} forks child jobs.
 * The parent's {@link #postCode()} and completion notification fire only after
 * all subtasks have finished.
 */
public abstract class Job implements Comparable<Job> {

    // ---- Priority ---------------------------------------------------------

    public enum Priority {
        CRITICAL,   // flight physics, camera — must complete this frame
        HIGH,       // near-field chunk generation, LOD updates
        NORMAL,     // load-ahead chunks, standard scene work
        LOW,        // prefetch / background generation
        IDLE        // deferred if frame is over time budget
    }

    /** Controls queue ordering. Default is {@link Priority#NORMAL}. */
    public Priority priority = Priority.NORMAL;

    // ---- GL-thread pinning ------------------------------------------------

    /**
     * When true this job goes to the {@link JobScheduler} GL lane and runs on
     * the render/GL thread instead of a worker.
     */
    public boolean glThread = false;

    // ---- Background (fire-and-forget) -------------------------------------

    /**
     * When true the job goes to the {@link JobScheduler} streaming lane rather
     * than the frame lane. {@link JobScheduler#runAndWait} does not wait for it,
     * so the update loop never blocks on it.
     *
     * Use for long-running work whose result is consumed asynchronously
     * (e.g. chunk generation — the GL upload job {@link #dependsOn} this one
     * and is dispatched when it completes).
     */
    public boolean background = false;

    // ---- Cancellation -----------------------------------------------------

    /**
     * Optional cancellation handle. Set before submitting.
     * The job should call {@link #isCancelled()} at safe points and return early.
     */
    public volatile CancelToken cancelToken = null;

    /** True if the cancel token or the group of this job has been cancelled. */
    public boolean isCancelled() {
        CancelToken token = cancelToken;
        if (token != null && token.isCancelled()) return true;
        // A run in progress answers to the group that is counting it.
        Status now = status;
        JobGroup owner = now == Status.NEW || now.isFinished() ? group : runGroup;
        return owner != null && owner.isCancelled();
    }

    // ---- Group ------------------------------------------------------------

    /** Optional owner of this job. Read when the job is submitted. */
    public JobGroup group = null;

    // ---- Cross-job dependencies -------------------------------------------

    /**
     * Jobs that must be DONE before this job runs. Read when the job is
     * submitted, so populate it before that.
     */
    public final List<Job> dependsOn = new ArrayList<>();

    /**
     * Returns true when no job in {@link #dependsOn} is unfinished. Diagnostic
     * only: a ready job may still be cancelled because a dependency failed.
     */
    public boolean isReady() {
        for (Job dep : dependsOn) {
            if (!dep.status.isFinished()) return false;
        }
        return true;
    }

    // ---- Completion state -------------------------------------------------

    public enum Status {
        NEW, WAITING, QUEUED, RUNNING, DONE, FAILED, CANCELLED;

        public boolean isFinished() {
            return this == DONE || this == FAILED || this == CANCELLED;
        }
    }

    /**
     * Written last when a run finishes, so whoever reads a finished status also
     * sees everything the job wrote.
     */
    private volatile Status status = Status.NEW;

    public Status getStatus() { return status; }

    public boolean isComplete() { return status == Status.DONE; }

    // ---- Internal state ---------------------------------------------------

    /**
     * Guards status changes, {@link #dependents} and the run counters. Never
     * held while taking another job's lock or calling out.
     */
    private final Object lock = new Object();

    private JobDispatcher dispatcher;

    /** The group counting the current run, whatever {@link #group} says now. */
    private JobGroup runGroup;

    /** Jobs waiting for this one to finish. Kept across a resubmit. */
    private List<Job> dependents;

    /** Unfinished dependencies, plus one while they are still being registered. */
    private final AtomicInteger pendingDependencies = new AtomicInteger();
    private volatile boolean    dependencyBroken;

    /** Unfinished subtasks, plus one while {@link #code()} runs. */
    private final AtomicInteger outstanding = new AtomicInteger();
    private Job                 parent;
    private volatile boolean    subtaskFailed;
    private volatile boolean    subtaskCancelled;

    private boolean          claimed;  // a thread has taken this run off QUEUED
    private volatile boolean skipped;  // ends CANCELLED without having run
    private boolean          threw;

    private long submittedRuns;
    private long settledRuns;          // runs whose notifications are all sent

    protected long lastDuration = 0;

    /**
     * Nanosecond timestamp of when this job was last submitted. Reset by
     * {@link JobScheduler#submit} for every run, so reused jobs such as the
     * per-tick camera job get an accurate wait_ms in the profiler rather than a
     * stale timestamp from construction.
     */
    long initTime;

    /**
     * Human-readable job name recorded in the profiler.
     * Defaults to the class simple name; override for anonymous subclasses:
     * <pre>
     *   Job j = new Job() { { name = "ChunkGenerate[0,0]"; } ... };
     * </pre>
     */
    public String name;

    // -----------------------------------------------------------------------

    public Job() {
        this.initTime = System.nanoTime();  // overwritten on each submit
        String simple = getClass().getSimpleName();
        this.name = (simple == null || simple.isEmpty()) ? "(anonymous)" : simple;
    }

    /**
     * Short flag string used in the profiler dump.
     * <ul>
     *   <li>{@code GL} — pinned to the render/GL thread</li>
     *   <li>{@code BG} — background (fire-and-forget, never blocks the tick)</li>
     *   <li>{@code FG} — normal foreground job (tick waits for completion)</li>
     * </ul>
     */
    public String flags() {
        if (glThread)   return "GL";
        if (background) return "BG";
        return "FG";
    }

    /** Override with the actual work. Must be safe to run on the worker pool
     *  unless {@link #glThread} is true. */
    public abstract void code();

    /**
     * Called once, after {@link #code()} and after all subtasks complete.
     * Override to do post-processing or to chain follow-up jobs.
     */
    public void postCode() { }

    /**
     * Runs once however a run ends, including one skipped without running,
     * before the result is visible to dependents and {@link #await()} callers.
     * Called with no lock held; must not throw or block.
     */
    void onFinish(Status outcome) { }

    // ---- Submission -------------------------------------------------------

    /**
     * Start a run on the given dispatcher.
     *
     * @return false, changing nothing, if a run is already in progress
     */
    boolean submitTo(JobDispatcher d) {
        return submit(d, null);
    }

    private boolean submit(JobDispatcher d, Job forkedBy) {
        JobGroup joined;
        synchronized (lock) {
            if (status != Status.NEW && !status.isFinished()) return false;
            joined           = group;
            runGroup         = joined;
            status           = Status.WAITING;
            dispatcher       = d;
            parent           = forkedBy;
            dependencyBroken = false;
            subtaskFailed    = false;
            subtaskCancelled = false;
            claimed          = false;
            skipped          = false;
            threw            = false;
            submittedRuns++;
            // The extra one stops a dependency that finishes during
            // registration from releasing the job early.
            pendingDependencies.set(1);
        }
        // Counted while that guard is held, so the run cannot finish uncounted.
        if (joined != null) joined.enter();
        for (Job dep : dependsOn) {
            pendingDependencies.incrementAndGet();
            Status ended = dep.addDependent(this);
            if (ended != null) {
                if (ended != Status.DONE) dependencyBroken = true;
                pendingDependencies.decrementAndGet();
            }
        }
        if (pendingDependencies.decrementAndGet() == 0) {
            Deque<Job> finished = new ArrayDeque<>();
            release(finished);
            settleAll(finished);
        }
        return true;
    }

    /** Registers a waiting job, or returns how this one ended if it already has. */
    private Status addDependent(Job dependent) {
        synchronized (lock) {
            if (status.isFinished()) return status;
            if (dependents == null) dependents = new ArrayList<>();
            dependents.add(dependent);
            return null;
        }
    }

    /**
     * Called by whoever dropped the dependency count to zero, hence once per run.
     * A job that must not run is added to {@code finished} rather than settled
     * here, so a long chain of them does not recurse.
     */
    private void release(Deque<Job> finished) {
        if (dependencyBroken || isCancelled()) {
            skipped = true;
            finished.add(this);
            return;
        }
        JobDispatcher target = dispatcher;
        synchronized (lock) {
            status = Status.QUEUED;
        }
        target.dispatch(this);
    }

    // ---- Execution --------------------------------------------------------

    /**
     * Run a QUEUED job on the current thread. Does nothing in any other state,
     * so a stale queue entry is harmless. Never throws.
     */
    void execute() {
        synchronized (lock) {
            if (status != Status.QUEUED || claimed) return;
            claimed = true;
            if (!isCancelled()) status = Status.RUNNING;
        }
        if (status != Status.RUNNING) {
            skipped = true;
            settle();
            return;
        }

        outstanding.set(1);
        long start = System.nanoTime();

        try {
            code();
        } catch (Throwable t) {
            // Log but do NOT rethrow — the run must always finish, or dependent
            // jobs (e.g. upload waiting on generate) wait forever.
            threw = true;
            report(t);
        }

        long end = System.nanoTime();
        lastDuration = end - start;
        JobProfiler.record(
                name,
                initTime, start, end,
                Thread.currentThread().getName(),
                flags());

        if (outstanding.decrementAndGet() == 0) settle();
    }

    /** Finish a QUEUED job as CANCELLED without running {@link #code()}. */
    void cancelBeforeRun() {
        synchronized (lock) {
            if (status != Status.QUEUED || claimed) return;
            claimed = true;
        }
        skipped = true;
        settle();
    }

    /** Blocks until the current (or, if NEW, the first) run finishes. Never call from a job. */
    public void await() throws InterruptedException {
        synchronized (lock) {
            long run = Math.max(submittedRuns, 1);
            while (settledRuns < run) lock.wait();
        }
    }

    // ---- Completion -------------------------------------------------------

    private void settle() {
        Deque<Job> finished = new ArrayDeque<>();
        finished.add(this);
        settleAll(finished);
    }

    /** Finishes each listed job, and every job that finishing it completes. */
    private static void settleAll(Deque<Job> finished) {
        Job job;
        while ((job = finished.poll()) != null) {
            job.finish(finished);
        }
    }

    /** The single end of a run: reached once, by whoever completed the job. */
    private void finish(Deque<Job> finished) {
        Status outcome = decideOutcome();
        onFinish(outcome);

        List<Job> waiting;
        Job       owner;
        JobGroup  counted;
        long      run;
        // Read everything belonging to this run now: once the status is
        // finished another thread may submit the job again.
        synchronized (lock) {
            status     = outcome;
            waiting    = dependents;
            dependents = null;
            owner      = parent;
            parent     = null;
            counted    = runGroup;
            run        = submittedRuns;
        }
        // After the status, so an idle group means every result is visible; before
        // the wake-up, so a caller of await() no longer sees this run counted.
        if (counted != null) counted.leave();

        if (waiting != null) {
            for (Job dependent : waiting) {
                if (outcome != Status.DONE) dependent.dependencyBroken = true;
                if (dependent.pendingDependencies.decrementAndGet() == 0) {
                    dependent.release(finished);
                }
            }
        }

        if (owner != null) {
            if (outcome == Status.FAILED)    owner.subtaskFailed    = true;
            if (outcome == Status.CANCELLED) owner.subtaskCancelled = true;
            if (owner.outstanding.decrementAndGet() == 0) finished.add(owner);
        }

        synchronized (lock) {
            settledRuns = Math.max(settledRuns, run);
            lock.notifyAll();
        }
    }

    private Status decideOutcome() {
        if (skipped)                          return Status.CANCELLED;
        if (threw || subtaskFailed)           return Status.FAILED;
        if (isCancelled() || subtaskCancelled) return Status.CANCELLED;
        try {
            postCode();
        } catch (Throwable t) {
            report(t);
            return Status.FAILED;
        }
        return Status.DONE;
    }

    private void report(Throwable t) {
        System.err.println("[Job] Uncaught exception in '" + name + "': " + t);
        t.printStackTrace(System.err);
    }

    // ---- Subtask tree -----------------------------------------------------

    /**
     * Forks a child job onto this job's dispatcher. This job will not call
     * {@link #postCode()} until all subtasks complete. The child takes this
     * job's priority and background flag, and its cancel token and group if it
     * has none of its own.
     * Must be called from within {@link #code()}.
     *
     * @throws IllegalStateException if this job is not running its code, or the
     *                               child already has a run in progress
     */
    public void addSubtask(Job subtask) {
        int count;
        do {
            count = outstanding.get();
            if (count == 0) {
                throw new IllegalStateException("addSubtask outside code() of '" + name + "'");
            }
        } while (!outstanding.compareAndSet(count, count + 1));

        subtask.priority   = priority;
        subtask.background = background;
        if (subtask.cancelToken == null) subtask.cancelToken = cancelToken;
        if (subtask.group == null)       subtask.group       = runGroup;
        subtask.initTime = System.nanoTime();

        if (!subtask.submit(dispatcher, this)) {
            outstanding.decrementAndGet();
            throw new IllegalStateException("Subtask '" + subtask.name + "' is already in flight");
        }
    }

    // ---- Accessors --------------------------------------------------------

    public long       getLastDuration()  { return lastDuration; }
    public long       getInitTime()      { return initTime; }

    // ---- Ordering ---------------------------------------------------------

    /**
     * Higher priority runs first. Within the same priority tier, longer
     * previous duration runs first (work-stealing heuristic).
     */
    @Override
    public int compareTo(Job other) {
        int pc = Integer.compare(this.priority.ordinal(), other.priority.ordinal());
        if (pc != 0) return pc;                                   // lower ordinal = higher priority
        return Long.compare(other.lastDuration, this.lastDuration); // longer first within tier
    }
}
