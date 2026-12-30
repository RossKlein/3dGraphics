package Ross.Modules.profile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Puts the workers' jobs into the frames they ran during. Jobs neither begin nor end with a frame, so for every kind of
 * job this counts how many were running at each moment of a frame; of the slowest frame it keeps the jobs themselves.
 *
 * <p>Of the {@link ProfileThread} only.
 */
final class JobTimes {

    private static final int    BINS         = 2000;    // moments beyond these are left out
    private static final long   BIN_NANOS    = (long) (Profile.BIN_MILLIS * 1e6);
    /** Without frames that would free them, jobs are not kept for longer than this. */
    private static final long   KEPT_NANOS   = 30_000_000_000L;

    /** One job on a worker. */
    static final class Run {
        final String name;
        final long   start, waited;
        long end;    // 0 while it runs

        Run(String name, long start, long waited) {
            this.name   = name;
            this.start  = start;
            this.waited = waited;
        }
    }

    private record Frame(long start, long end, boolean slowest) { }

    private final Deque<Run>            runs     = new ArrayDeque<>();
    private final List<Frame>           frames   = new ArrayList<>();
    private final Map<String, double[]> running  = new LinkedHashMap<>();
    private final double[]              covered  = new double[BINS];    // frames that lasted until then

    private Frame     slowest;
    private List<Run> slowestRuns = List.of();

    Run begin(String name, long time, long waited) {
        Run run = new Run(name, time, waited);
        runs.add(run);
        return run;
    }

    void frame(long start, long end, boolean slowestYet) { frames.add(new Frame(start, end, slowestYet)); }

    void forget() {
        frames.clear();
        running.clear();
        Arrays.fill(covered, 0);
        slowest     = null;
        slowestRuns = List.of();
        runs.removeIf(run -> run.end != 0);
    }

    /** Counts the frames that have ended. To be called once everything the workers did during them has been read. */
    void count(long now) {
        long counted = now - KEPT_NANOS;
        for (Frame frame : frames) {
            spread(covered, 0, frame.end - frame.start);
            List<Run> during = new ArrayList<>();
            for (Run run : runs) {
                long from = Math.max(run.start, frame.start);
                long to   = run.end == 0 ? frame.end : Math.min(run.end, frame.end);
                if (from >= to) continue;
                during.add(run);
                spread(running.computeIfAbsent(run.name, n -> new double[BINS]), from - frame.start, to - frame.start);
            }
            if (frame.slowest) {
                slowest     = frame;
                slowestRuns = during;
            }
            counted = Math.max(counted, frame.end);
        }
        frames.clear();
        long done = counted;
        runs.removeIf(run -> run.end != 0 && run.end <= done);
    }

    /** Adds 1 to every bin between two times, and a part of it to those only partly between them. */
    private static void spread(double[] bins, long from, long to) {
        for (int i = (int) Math.min(BINS, from / BIN_NANOS); i < BINS && i * BIN_NANOS < to; i++) {
            long begin = Math.max(from, i * BIN_NANOS), end = Math.min(to, (i + 1) * BIN_NANOS);
            bins[i] += (double) (end - begin) / BIN_NANOS;
        }
    }

    // ---- Results -----------------------------------------------------------

    /** @param millis how much of a frame to tell of */
    List<Profile.Band> bands(double millis) {
        int length = (int) Math.min(BINS, Math.ceil(millis / Profile.BIN_MILLIS));
        List<Profile.Band> bands = new ArrayList<>();
        running.forEach((name, sum) -> {
            double[] average = new double[length];
            for (int i = 0; i < length; i++) average[i] = covered[i] == 0 ? 0 : sum[i] / covered[i];
            bands.add(new Profile.Band(name, average));
        });
        return List.copyOf(bands);
    }

    List<Profile.Span> slowest(long now) {
        List<Profile.Span> spans = new ArrayList<>();
        for (Run run : slowestRuns) {
            long end = run.end == 0 ? now : run.end;
            spans.add(new Profile.Span(run.name, (run.start - slowest.start) * 1e-6, (end - run.start) * 1e-6,
                    run.waited * 1e-6, run.end == 0));
        }
        return List.copyOf(spans);
    }
}
