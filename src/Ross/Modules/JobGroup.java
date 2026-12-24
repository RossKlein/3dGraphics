package Ross.Modules;

/**
 * Everything one owner started, so it can all be cancelled and waited for
 * together, typically before freeing what those jobs use.
 *
 * <pre>{@code
 * JobGroup group = new JobGroup("overworld");
 * gen.group = group;
 * scheduler.submit(gen);
 * // later, when the owner goes away:
 * group.cancel();
 * group.awaitIdle();      // no job of the group is touching anything now
 * }</pre>
 *
 * A job belongs to the group it had when its run was submitted; changing
 * {@link Job#group} affects only later runs.
 *
 * <h3>Cancellation</h3>
 * {@link #cancel()} only raises a flag, which {@link Job#isCancelled()}
 * reports. A job therefore stays in flight until the scheduler reaches it: a
 * queued job until it is taken off its lane, a waiting job until its
 * dependencies finish, a running job until {@code code()} returns.
 */
public final class JobGroup {

    private final String name;

    private volatile boolean cancelled;

    /** Guards {@link #inFlight}. No job lock is ever taken while holding it. */
    private final Object lock = new Object();

    private int inFlight;

    public JobGroup(String name) {
        this.name = name;
    }

    public String getName() { return name; }

    // ---- Cancellation -----------------------------------------------------

    /**
     * Permanently cancels the group. Jobs that have not started, including any
     * submitted afterwards, finish CANCELLED without running.
     */
    public void cancel() {
        cancelled = true;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    // ---- Counting ---------------------------------------------------------

    /** Runs of this group's jobs that are submitted and not finished. */
    public int inFlight() {
        synchronized (lock) {
            return inFlight;
        }
    }

    /**
     * Blocks until no job of the group is in flight; everything those jobs wrote
     * is then visible to the caller. Never call from a job of this group. On the
     * GL thread, keep calling {@link JobScheduler#drainGl} until
     * {@link #inFlight()} is zero instead, because queued GL jobs cannot finish
     * while that thread is blocked here.
     */
    public void awaitIdle() throws InterruptedException {
        synchronized (lock) {
            while (inFlight > 0) lock.wait();
        }
    }

    /** A run of one of this group's jobs has started. */
    void enter() {
        synchronized (lock) {
            inFlight++;
        }
    }

    /** A run counted by {@link #enter()} has finished. */
    void leave() {
        synchronized (lock) {
            if (--inFlight == 0) lock.notifyAll();
        }
    }
}
