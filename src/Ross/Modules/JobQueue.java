package Ross.Modules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Thread-safe job queue for one phase of the engine loop (update or render).
 *
 * Only jobs that are ready to run are stored here; a job with unfinished
 * {@link Job#dependsOn} entries dispatches itself to this queue once they are
 * done.
 *
 * <h3>GL-thread routing</h3>
 * Jobs with {@link Job#glThread} = true are NOT routed through this queue's
 * {@link #frameCall()} output. Instead, {@link JobModule#updateJobs} detects
 * the flag and moves them to {@link JobModule#glJobs} before submitting
 * anything to the worker pool.
 *
 * <h3>Frame call</h3>
 * {@link #frameCall()} drains all ready pending jobs, sorts them by
 * {@link Job.Priority} first and then by longest previous duration (work-
 * stealing heuristic), and returns the ordered list for submission.
 */
public class JobQueue implements JobDispatcher {

    /** Jobs that are ready to run — drained each frame. */
    private final ConcurrentLinkedQueue<Job> pendingJobs = new ConcurrentLinkedQueue<>();

    public JobQueue() { }

    // ---- Assignment -------------------------------------------------------

    /**
     * Start a run of the job on this queue. It appears in {@link #frameCall()}
     * once its dependencies are done. Ignored if a run is already in progress.
     */
    public void assign(Job job) {
        // Stamp dispatch time so wait_ms = start - initTime reflects actual
        // scheduler latency for this tick, even for singleton/reused jobs.
        job.initTime = System.nanoTime();
        job.submitTo(this);
    }

    @Override
    public void dispatch(Job job) {
        pendingJobs.add(job);
    }

    // ---- Frame call -------------------------------------------------------

    /**
     * Drain all currently-pending jobs, sort them, and return as an ordered
     * list for this frame. Jobs still waiting on dependencies are not included —
     * they will appear in a future frame once those complete.
     *
     * Sort order: {@link Job.Priority} ascending (CRITICAL first), then
     * longest previous duration first within the same tier.
     */
    public LinkedList<Job> frameCall() {
        List<Job> collected = new ArrayList<>();

        Job job;
        while ((job = pendingJobs.poll()) != null) {
            collected.add(job);
        }

        Collections.sort(collected);   // relies on Job.compareTo() — priority tier, then duration

        return new LinkedList<>(collected);
    }

    // ---- Diagnostics ------------------------------------------------------

    /** Jobs ready to run and not yet drained. */
    public int size() {
        return pendingJobs.size();
    }
}
