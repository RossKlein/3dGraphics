package Ross.Modules.config;

/**
 * Tuning of the engine itself. The same for every world and not a player choice.
 *
 * @param ticksPerSecond   rate of the update loop
 * @param workers          worker threads, sized for a 4-thread CPU next to the update and render threads
 * @param maxStreamingJobs streaming jobs that may run at once; below {@code workers} so frame work always has a thread
 * @param glUploadBudgetMs time per rendered frame for queued GL uploads
 */
public record EngineConfig(
        double ticksPerSecond,
        int    workers,
        int    maxStreamingJobs,
        double glUploadBudgetMs) {

    public static final EngineConfig DEFAULT = new EngineConfig(100, 3, 2, 2.0);
}
