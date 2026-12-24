package Ross.Modules;

/**
 * Lightweight cancellation handle for long-running jobs (e.g. chunk generation).
 *
 * Usage:
 * <pre>{@code
 * CancelToken token = new CancelToken();
 * Job gen = new Job() {
 *     public void code() {
 *         for (int part = 0; part < parts.length; part++) {
 *             if (token.isCancelled()) return;
 *             parts[part] = build(part);
 *         }
 *     }
 * };
 * gen.cancelToken = token;
 * // later, when the chunk leaves load range:
 * token.cancel();
 * }</pre>
 *
 * A job cancelled before it starts never runs. A running job is not interrupted:
 * it should return early at its next safe point. Either way it ends CANCELLED,
 * so jobs that depend on it, such as an upload, do not run.
 */
public final class CancelToken {

    private volatile boolean cancelled = false;

    /** Signal that the associated job(s) should abort at their next safe point. */
    public void cancel() {
        cancelled = true;
    }

    /** Returns true once {@link #cancel()} has been called. */
    public boolean isCancelled() {
        return cancelled;
    }

    /** Reset to un-cancelled state (use with care — only before re-submitting). */
    public void reset() {
        cancelled = false;
    }
}
