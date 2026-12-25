package Ross.Modules.profile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/** Reads what the recorded threads note and adds it up, so that they do not have to. */
final class ProfileThread extends Thread {

    private static final long DRAIN_MILLIS   = 50;
    private static final long PUBLISH_NANOS  = 500_000_000L;
    private static final double NANOS_TO_MILLIS = 1e-6;

    /** Of a job's name: a place such as {@code 3,-7}, what tells one stone or rock from another, any other number. */
    private static final Pattern PLACE  = Pattern.compile("[ :]?-?\\d+,-?\\d+");
    private static final Pattern MEMBER = Pattern.compile("(?<=:)[a-z]*\\d\\w*-(?=[a-z])");
    private static final Pattern NUMBER = Pattern.compile(" ?\\d+");

    private final List<Recorded>            threads = new CopyOnWriteArrayList<>();
    private final Map<String, LongSupplier> gauges = new ConcurrentHashMap<>();

    private volatile boolean restart;
    private volatile Profile latest = Profile.NOTHING;

    /** As {@link Profile#screen}. */
    volatile double screen;

    // Of this thread only, from here on.
    private final Map<String, long[]> readings = new LinkedHashMap<>();    // sum, count, most
    private final JobTimes jobs = new JobTimes();
    private long since;

    ProfileThread() {
        super("profiler");
        setDaemon(true);
        setPriority(MIN_PRIORITY + 1);
    }

    void add(Recording recording) { threads.add(new Recorded(recording)); }

    void remove(Recording recording) { threads.removeIf(thread -> thread.recording == recording); }

    void gauge(String name, LongSupplier value) { gauges.put(name, value); }

    void restart() {
        latest  = Profile.NOTHING;
        restart = true;
    }

    Profile latest() { return latest; }

    @Override
    public void run() {
        since = System.nanoTime();
        long published = since;
        while (true) {
            try {
                Thread.sleep(DRAIN_MILLIS);
            } catch (InterruptedException e) {
                return;
            }
            try {
                boolean fresh = restart;
                restart = false;
                // The frames first, so that all that the workers did during them has been read as well.
                for (Recorded thread : threads) if (thread.recording.lane == Lane.FRAME) thread.recording.drain(thread);
                for (Recorded thread : threads) if (thread.recording.lane != Lane.FRAME) thread.recording.drain(thread);
                if (fresh) {
                    since = System.nanoTime();
                    published = since;
                    readings.clear();
                    for (Recorded thread : threads) thread.forget();
                    jobs.forget();
                    continue;
                }
                gauges.forEach((name, value) -> {
                    long   now = value.getAsLong();
                    long[] sum = readings.computeIfAbsent(name, n -> new long[3]);
                    sum[0] += now;
                    sum[1]++;
                    sum[2] = Math.max(sum[2], now);
                });
                long now = System.nanoTime();
                jobs.count(now);
                if (now - published >= PUBLISH_NANOS) {
                    published = now;
                    Profile profile = publish(now);
                    // One that was asked to be forgotten meanwhile is not to come back.
                    if (!restart) latest = profile;
                }
            } catch (RuntimeException e) {
                // The game goes on without a profile.
                System.err.println("[Profiler] stopped: " + e);
                e.printStackTrace(System.err);
                return;
            }
        }
    }

    // ---- Adding up ---------------------------------------------------------

    /** A scope as it is being added up: over everything, over the run at hand, and as of the slowest run. */
    private static final class Sum {
        final String name;
        final Kind   kind;
        final Map<String, Sum> children = new LinkedHashMap<>();

        long nanos, calls, longest, waited, longestWait;
        long runNanos, runCalls, runStart;
        long starts, startRuns, slowStart;    // of the first call in a run, since the run began
        long slowNanos, slowCalls;

        Sum(String name, Kind kind) {
            this.name = name;
            this.kind = kind;
        }

        void add(long inWindow, long whole, long sinceRun) {
            if (runCalls == 0) runStart = sinceRun;
            runNanos += inWindow;
            runCalls++;
            longest = Math.max(longest, whole);
        }

        void endRun(boolean slowest) {
            nanos += runNanos;
            calls += runCalls;
            if (runCalls > 0) {
                starts += runStart;
                startRuns++;
            }
            if (slowest) {
                slowNanos = runNanos;
                slowCalls = runCalls;
                slowStart = runStart;
            }
            runNanos = runCalls = runStart = 0;
            for (Sum child : children.values()) child.endRun(slowest);
        }
    }

    /** One recorded thread. */
    private final class Recorded implements Recording.Reader {
        final Recording recording;
        Sum root = new Sum("", Kind.WORK);

        private final List<Sum>  open    = new ArrayList<>();
        private final List<Long> started = new ArrayList<>();
        private long runs, slowest;
        private JobTimes.Run job;

        Recorded(Recording recording) { this.recording = recording; }

        /** Drops the sums. A job that is running stays open, and counts from now; a run that is under way is dropped. */
        void forget() {
            Sum fresh = new Sum("", Kind.WORK), at = fresh;
            for (int i = 0; i < open.size(); i++) {
                Sum again = new Sum(open.get(i).name, open.get(i).kind);
                at.children.put(again.name, again);
                open.set(i, again);
                at = again;
            }
            root = fresh;
            runs = slowest = 0;
        }

        @Override
        public void begin(String name, Kind kind, long time, long waited) {
            String called = kind == Kind.JOB ? plain(name) : name;
            Sum within = open.isEmpty() ? root : open.get(open.size() - 1);
            Sum sum    = within.children.computeIfAbsent(called, n -> new Sum(n, kind));
            sum.waited     += waited;
            sum.longestWait = Math.max(sum.longestWait, waited);
            if (open.isEmpty() && recording.lane == Lane.WORKERS) job = jobs.begin(called, time, waited);
            open.add(sum);
            started.add(time);
        }

        @Override
        public void end(long time) {
            if (open.isEmpty()) return;
            Sum  sum   = open.remove(open.size() - 1);
            long start = started.remove(started.size() - 1);
            sum.add(Math.max(0, time - Math.max(start, since)), time - start,
                    open.isEmpty() ? 0 : start - started.get(0));
            if (!open.isEmpty()) return;
            if (job != null) job.end = time;
            job = null;

            if (recording.lane.run == null) {
                root.endRun(false);
            } else if (start >= since) {
                boolean slow = time - start > slowest;
                if (slow) slowest = time - start;
                runs++;
                root.endRun(slow);
                if (recording.lane == Lane.FRAME) jobs.frame(start, time, slow);
            } else {
                forget();
            }
        }

        /** Nanoseconds that a scope which is still open has been so, or 0. Of a lane without runs. */
        long openFor(Sum sum, long now) {
            if (recording.lane.run != null) return 0;
            int at = open.indexOf(sum);
            return at < 0 ? 0 : Math.max(0, now - Math.max(started.get(at), since));
        }
    }

    /** The name without what differs between jobs of the same sort. */
    static String plain(String job) {
        String name = PLACE.matcher(job).replaceAll("");
        name = MEMBER.matcher(name).replaceAll("");
        name = NUMBER.matcher(name).replaceAll("");
        return name.endsWith(":") ? name.substring(0, name.length() - 1) : name;
    }

    // ---- Publishing --------------------------------------------------------

    private Profile publish(long now) {
        double seconds = (now - since) * 1e-9;
        List<Profile.LaneProfile> lanes = new ArrayList<>();
        for (Lane lane : Lane.values()) {
            List<Recorded> of = threads.stream().filter(thread -> thread.recording.lane == lane).toList();
            if (of.isEmpty()) continue;
            if (lane.run == null) lanes.add(shared(lane, of, seconds, now));
            else                  runs(lane, of.get(of.size() - 1), lanes);
        }
        List<Profile.Gauge> read = new ArrayList<>();
        readings.forEach((name, sum) -> read.add(new Profile.Gauge(name, (double) sum[0] / sum[1], sum[2])));
        Profile frames = new Profile(seconds, screen, List.copyOf(lanes), List.copyOf(read), List.of(), List.of());
        return new Profile(seconds, screen, frames.lanes(), frames.gauges(),
                jobs.bands(frames.millisPerRun(Lane.FRAME)), jobs.slowest(now));
    }

    private static void runs(Lane lane, Recorded thread, List<Profile.LaneProfile> into) {
        Sum run = thread.root.children.get(lane.run);
        if (run == null || thread.runs == 0) return;
        into.add(new Profile.LaneProfile(lane, 1, thread.runs, node(run, false), node(run, true), List.of()));
    }

    private static Profile.LaneProfile shared(Lane lane, List<Recorded> threads, double seconds, long now) {
        // What no job accounts for is time in which there was nothing to do.
        Merged       all  = new Merged("all workers", Kind.WAIT);
        List<Double> busy = new ArrayList<>();
        for (Recorded thread : threads) {
            double before = all.childMillis();
            all.take(thread, thread.root, now);
            busy.add(seconds == 0 ? 0 : (all.childMillis() - before) / (1000 * seconds));
        }
        all.millis = 1000 * seconds * threads.size();
        return new Profile.LaneProfile(lane, threads.size(), 0, all.node(), null, List.copyOf(busy));
    }

    private static Profile.Node node(Sum sum, boolean slowest) {
        List<Profile.Node> children = new ArrayList<>();
        for (Sum child : sum.children.values()) {
            if ((slowest ? child.slowCalls : child.calls) > 0) children.add(node(child, slowest));
        }
        double start = slowest ? sum.slowStart : (double) sum.starts / Math.max(1, sum.startRuns);
        return new Profile.Node(sum.name, sum.kind, start * NANOS_TO_MILLIS, (slowest ? sum.slowNanos : sum.nanos) * NANOS_TO_MILLIS,
                slowest ? sum.slowCalls : sum.calls, sum.longest * NANOS_TO_MILLIS, sum.waited * NANOS_TO_MILLIS,
                sum.longestWait * NANOS_TO_MILLIS, List.copyOf(children));
    }

    /** The same scope of several threads. */
    private static final class Merged {
        final String name;
        final Kind   kind;
        final Map<String, Merged> children = new LinkedHashMap<>();
        double millis, longest, waited, longestWait;
        long   calls;

        Merged(String name, Kind kind) {
            this.name = name;
            this.kind = kind;
        }

        void take(Recorded thread, Sum sum, long now) {
            // What runs still counts as far as it has come, or a job of many seconds would be missing until its end.
            double open = thread.openFor(sum, now) * NANOS_TO_MILLIS;
            millis      += (sum.nanos + sum.runNanos) * NANOS_TO_MILLIS + open;
            calls       += sum.calls + sum.runCalls + (open > 0 ? 1 : 0);
            longest      = Math.max(longest, Math.max(open, sum.longest * NANOS_TO_MILLIS));
            waited      += sum.waited * NANOS_TO_MILLIS;
            longestWait  = Math.max(longestWait, sum.longestWait * NANOS_TO_MILLIS);
            for (Sum child : sum.children.values()) {
                children.computeIfAbsent(child.name, n -> new Merged(n, child.kind)).take(thread, child, now);
            }
        }

        double childMillis() {
            double sum = 0;
            for (Merged child : children.values()) sum += child.millis;
            return sum;
        }

        Profile.Node node() {
            return new Profile.Node(name, kind, 0, millis, calls, longest, waited, longestWait,
                    children.values().stream().filter(child -> child.calls > 0).map(Merged::node).toList());
        }
    }
}