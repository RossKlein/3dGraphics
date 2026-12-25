package Ross.Modules;

import Ross.Modules.profile.Lane;
import Ross.Modules.profile.Profiler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Runs jobs on one pool of worker threads and the GL thread.
 *
 * <h3>Lanes</h3>
 * A ready job goes to exactly one lane:
 * <ul>
 *   <li>GL ({@link Job#glThread}) — run by {@link #drainGl} or
 *       {@link #runAndWaitOnGlThread}, never by a worker</li>
 *   <li>streaming ({@link Job#background}) — long work, at most
 *       {@code maxStreaming} at once</li>
 *   <li>frame (everything else) — taken before any streaming job</li>
 * </ul>
 * Within a lane jobs run in {@link Job#compareTo} order, ties in the order they
 * became ready.
 *
 * <h3>Why a tick never sits behind a tile</h3>
 * {@code maxStreaming} is smaller than the worker count, so at least one worker
 * is always free for frame work. This only holds if a frame job does not
 * {@link Job#dependsOn depend on} a streaming or GL job: such a job would make
 * {@link #runAndWait} wait for the other lane, and for a GL job would hang if
 * the GL thread is the one waiting.
 */
public final class JobScheduler implements JobDispatcher {

    /**
     * A queued job with its ordering key. The key is copied before the lock is
     * taken, so the heap never calls into a job and cannot be disturbed by a
     * priority changed while the job is queued.
     */
    private record Entry(Job job, int rank, long duration, long sequence) { }

    /** Same order as {@link Job#compareTo}, then first come first served. */
    private static final Comparator<Entry> ORDER = (a, b) -> {
        int c = Integer.compare(a.rank, b.rank);
        if (c != 0) return c;
        c = Long.compare(b.duration, a.duration);
        return c != 0 ? c : Long.compare(a.sequence, b.sequence);
    };

    // ---- State, all guarded by lock ---------------------------------------

    private final ReentrantLock lock = new ReentrantLock();

    /** Workers wait here for a job they are allowed to take. */
    private final Condition work = lock.newCondition();

    /** {@link #runAndWaitOnGlThread} waits here for a GL job or a finished one. */
    private final Condition progress = lock.newCondition();

    private final PriorityQueue<Entry> frame     = new PriorityQueue<>(ORDER);
    private final PriorityQueue<Entry> streaming = new PriorityQueue<>(ORDER);
    private final PriorityQueue<Entry> gl        = new PriorityQueue<>(ORDER);

    private final int maxStreaming;
    private int     runningStreaming;
    private long    sequence;
    /** Changes whenever {@link #progress} is signalled, so no signal is missed. */
    private long    progressCount;
    private boolean stopped;

    // -----------------------------------------------------------------------

    public JobScheduler(int workers, int maxStreaming) {
        if (maxStreaming < 1 || maxStreaming >= workers) {
            throw new IllegalArgumentException(
                    "need 1 <= maxStreaming < workers, got " + maxStreaming + " and " + workers);
        }
        this.maxStreaming = maxStreaming;
        for (int i = 1; i <= workers; i++) {
            Thread t = new Thread(this::work, "worker-" + i);
            t.setDaemon(true);
            t.start();
        }
        Profiler.gauge("long jobs waiting", this::queuedStreaming);
        Profiler.gauge("uploads waiting", this::queuedGl);
    }

    // ---- Submission -------------------------------------------------------

    /**
     * Start a run of the job.
     *
     * @return false, changing nothing, if a run is already in progress
     */
    public boolean submit(Job job) {
        boolean started = job.submitTo(this);
        // A job that must not run finishes inside submitTo, along with whatever
        // was waiting for it.
        signalProgress();
        return started;
    }

    /** Puts a ready job in its lane; after shutdown, cancels it instead. */
    @Override
    public void dispatch(Job job) {
        boolean glJob     = job.glThread;
        boolean streamJob = job.background;
        int     rank      = job.priority.ordinal();
        long    duration  = job.getLastDuration();

        lock.lock();
        try {
            if (!stopped) {
                Entry entry = new Entry(job, rank, duration, sequence++);
                if (glJob) {
                    gl.add(entry);
                    progressCount++;
                    progress.signalAll();
                } else {
                    (streamJob ? streaming : frame).add(entry);
                    work.signal();
                }
                return;
            }
        } finally {
            lock.unlock();
        }
        job.cancelBeforeRun();
        signalProgress();
    }

    // ---- Waiting ----------------------------------------------------------

    /**
     * Submit all jobs in order and return once every one that is neither
     * background nor GL has finished, subtasks included. The calling thread
     * runs queued frame jobs while it waits. Never call from a job.
     */
    public void runAndWait(List<Job> jobs) {
        List<Job> awaited = new ArrayList<>();
        for (Job job : jobs) {
            if (!job.background && !job.glThread) awaited.add(job);
            submit(job);
        }

        Job next;
        while ((next = pollFrame()) != null) {
            next.execute();
            signalProgress();
        }

        boolean interrupted = false;
        try (Profiler.Scope s = Profiler.waiting("wait for workers")) {
            for (Job job : awaited) {
                while (true) {
                    try {
                        job.await();
                        break;
                    } catch (InterruptedException e) {
                        interrupted = true;  // returning early would expose unfinished results
                    }
                }
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    /**
     * Like {@link #runAndWait}, but for the GL thread: also waits for the GL
     * jobs in the list and runs queued GL jobs here, with no time budget.
     */
    public void runAndWaitOnGlThread(List<Job> jobs) {
        List<Job> awaited = new ArrayList<>();
        for (Job job : jobs) {
            if (job.glThread || !job.background) awaited.add(job);
            submit(job);
        }

        while (true) {
            long seen;
            Job  next;
            lock.lock();
            try {
                seen = progressCount;
                next = poll(gl);
                if (next == null) next = poll(frame);
            } finally {
                lock.unlock();
            }
            if (next != null) {
                next.execute();
                signalProgress();
                continue;
            }
            if (allFinished(awaited)) return;

            lock.lock();
            try {
                // Anything that happened since the queues were read has moved
                // the count, so this cannot sleep through it.
                while (progressCount == seen) progress.awaitUninterruptibly();
            } finally {
                lock.unlock();
            }
        }
    }

    private static boolean allFinished(List<Job> jobs) {
        for (Job job : jobs) {
            if (!job.getStatus().isFinished()) return false;
        }
        return true;
    }

    // ---- GL lane ----------------------------------------------------------

    /**
     * Run queued GL jobs on the calling thread, which must own the GL context,
     * until the lane is empty or the budget is spent. The budget is checked
     * after each job, so a queued job always makes progress.
     *
     * @return the number of jobs run, not counting cancelled ones
     */
    public int drainGl(double budgetMs) {
        long start = System.nanoTime();
        int  run   = 0;
        while (true) {
            Job job;
            lock.lock();
            try {
                job = poll(gl);
            } finally {
                lock.unlock();
            }
            if (job == null) return run;

            if (job.isCancelled()) {
                job.cancelBeforeRun();
                signalProgress();
                continue;
            }
            job.execute();
            signalProgress();
            run++;
            if ((System.nanoTime() - start) / 1_000_000.0 >= budgetMs) return run;
        }
    }

    // ---- Diagnostics ------------------------------------------------------

    public int queuedFrame()      { return locked(frame); }
    public int queuedStreaming()  { return locked(streaming); }
    public int queuedGl()         { return locked(gl); }

    public int runningStreaming() {
        lock.lock();
        try {
            return runningStreaming;
        } finally {
            lock.unlock();
        }
    }

    private int locked(PriorityQueue<Entry> lane) {
        lock.lock();
        try {
            return lane.size();
        } finally {
            lock.unlock();
        }
    }

    // ---- Shutdown ---------------------------------------------------------

    /**
     * Stop the workers and cancel everything queued, which also cancels the
     * jobs waiting on those. Jobs already running are left to finish. Does not
     * wait for the workers to exit.
     */
    public void shutdown() {
        List<Job> abandoned = new ArrayList<>();
        lock.lock();
        try {
            stopped = true;
            Job job;
            while ((job = poll(frame)) != null)     abandoned.add(job);
            while ((job = poll(streaming)) != null) abandoned.add(job);
            while ((job = poll(gl)) != null)        abandoned.add(job);
            work.signalAll();
        } finally {
            lock.unlock();
        }
        for (Job job : abandoned) job.cancelBeforeRun();
        signalProgress();
    }

    // ---- Workers ----------------------------------------------------------

    private void work() {
        Profiler.join(Lane.WORKERS);
        try {
            workerLoop();
        } finally {
            Profiler.leave();
        }
    }

    private void workerLoop() {
        while (true) {
            Job     job;
            boolean isStreaming = false;
            lock.lock();
            try {
                while (!stopped && frame.isEmpty()
                        && (streaming.isEmpty() || runningStreaming >= maxStreaming)) {
                    work.awaitUninterruptibly();
                }
                if (stopped) return;
                job = poll(frame);
                if (job == null) {
                    job = poll(streaming);
                    // Counted under the same lock as the pick, or two workers
                    // could both take the last slot.
                    runningStreaming++;
                    isStreaming = true;
                }
            } finally {
                lock.unlock();
            }

            try {
                job.execute();
            } finally {
                Thread.interrupted();  // one job's interrupt must not reach the next
                if (isStreaming) releaseStreamingSlot();
                signalProgress();
            }
        }
    }

    private void releaseStreamingSlot() {
        lock.lock();
        try {
            runningStreaming--;
            work.signal();
        } finally {
            lock.unlock();
        }
    }

    // ---- Helpers ----------------------------------------------------------

    /** Next job of a lane, or null. The caller holds the lock. */
    private static Job poll(PriorityQueue<Entry> lane) {
        Entry entry = lane.poll();
        return entry == null ? null : entry.job;
    }

    private Job pollFrame() {
        lock.lock();
        try {
            return poll(frame);
        } finally {
            lock.unlock();
        }
    }

    private void signalProgress() {
        lock.lock();
        try {
            progressCount++;
            progress.signalAll();
        } finally {
            lock.unlock();
        }
    }
}
