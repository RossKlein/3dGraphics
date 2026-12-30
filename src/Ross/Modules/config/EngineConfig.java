package Ross.Modules.config;

/**
 * Tuning of the engine itself. The same for every world and not a player choice.
 *
 * @param ticksPerSecond   rate of the update loop
 * @param workers          worker threads, next to the update and render threads
 * @param maxStreamingJobs streaming jobs that may run at once; below {@code workers} so frame work always has a thread
 * @param glUploadBudgetMs time per rendered frame for queued GL uploads
 */
public record EngineConfig(
        double ticksPerSecond,
        int    workers,
        int    maxStreamingJobs,
        double glUploadBudgetMs) {

    public static final EngineConfig DEFAULT = ofMachine(Runtime.getRuntime().availableProcessors());

    /** Five workers to eight of the processor's threads, which leaves the rest to the game's own threads and the system. */
    static EngineConfig ofMachine(int threads) {
        int workers = Math.max(3, Math.min(MOST_WORKERS, threads * 5 / 8));
        return new EngineConfig(100, workers, workers - 1, 2.0);
    }

    /** More have not been tried, and each has working memory of its own. */
    private static final int MOST_WORKERS = 10;
}
