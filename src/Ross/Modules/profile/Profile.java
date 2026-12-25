package Ross.Modules.profile;

import java.util.List;

/**
 * What the program did over some time, the same work of every frame added up. Never changes once made.
 *
 * @param seconds covered
 * @param screen  milliseconds between two pictures of a screen that frames wait for, or 0 if they do not
 * @param bands   when in a frame the workers' jobs run, by the kind of job
 * @param spans   the jobs that ran during the slowest frame
 */
public record Profile(double seconds, double screen, List<LaneProfile> lanes, List<Gauge> gauges, List<Band> bands,
                      List<Span> spans) {

    static final Profile NOTHING = new Profile(0, 0, List.of(), List.of(), List.of(), List.of());

    /** Of a frame, what one number of a {@link Band} covers. */
    public static final double BIN_MILLIS = 0.1;

    /** What a frame spends this much of its time on is what it is held back by. */
    private static final double BOUND = 0.85;

    /**
     * @param threads that were added up
     * @param runs    frames or ticks covered; 0 for a lane without runs
     * @param total   over all runs. Without runs its time is that of all threads together, idle or not
     * @param slowest the run that took longest by itself, or null
     * @param busy    share of the time that each thread had work, for a lane without runs
     */
    public record LaneProfile(Lane lane, int threads, long runs, Node total, Node slowest, List<Double> busy) { }

    /**
     * A scope within the scopes round it.
     *
     * @param start       milliseconds from the beginning of the run to the first one in it, on average; 0 without runs
     * @param millis      altogether, what is inside it included
     * @param longest     milliseconds of the longest single one
     * @param waited      milliseconds that jobs were ready before they ran, altogether
     * @param longestWait the most that one job waited
     * @param children    in the order they were first seen
     */
    public record Node(String name, Kind kind, double start, double millis, long calls, double longest, double waited,
                       double longestWait, List<Node> children) {

        /** Milliseconds that none of the children account for. */
        public double own() {
            double own = millis;
            for (Node child : children) own -= child.millis;
            return Math.max(0, own);
        }

        /** Milliseconds within it that were spent waiting. */
        public double waiting() {
            if (kind == Kind.WAIT) return millis;
            double sum = 0;
            for (Node child : children) sum += child.waiting();
            return sum;
        }

        /** The first scope of that name in it, or null. */
        public Node find(String wanted) {
            if (name.equals(wanted)) return this;
            for (Node child : children) {
                Node found = child.find(wanted);
                if (found != null) return found;
            }
            return null;
        }
    }

    /** @param running how many of the kind are running, on average, at each {@link #BIN_MILLIS} of an average frame */
    public record Band(String name, double[] running) { }

    /**
     * One job.
     *
     * @param start   milliseconds after the frame began, less than 0 if it was running already
     * @param millis  that it took, also outside the frame
     * @param waited  milliseconds that it was ready before it ran
     * @param running whether it had not ended yet, so that it takes longer
     */
    public record Span(String name, double start, double millis, double waited, boolean running) { }

    public record Gauge(String name, double average, long most) { }

    /** What keeps frames from coming faster. */
    public enum Limit { UNKNOWN, FRAME_RATE, PROCESSOR, GRAPHICS_CARD, BOTH, SCREEN }

    /** The lane, or null if nothing of it has been recorded. */
    public LaneProfile lane(Lane wanted) {
        for (LaneProfile lane : lanes) {
            if (lane.lane() == wanted) return lane;
        }
        return null;
    }

    /** Of a kind of job, or null. */
    public Band band(String name) {
        for (Band band : bands) {
            if (band.name().equals(name)) return band;
        }
        return null;
    }

    /** Milliseconds of an average run, or 0. */
    public double millisPerRun(Lane wanted) {
        LaneProfile lane = lane(wanted);
        return lane == null || lane.runs() == 0 ? 0 : lane.total().millis() / lane.runs();
    }

    /** Milliseconds of an average frame in which the drawing thread was at work rather than waiting. */
    public double drawingWork() {
        LaneProfile frame = lane(Lane.FRAME);
        if (frame == null || frame.runs() == 0) return 0;
        return (frame.total().millis() - frame.total().waiting()) / frame.runs();
    }

    /**
     * The drawing thread is either at work or waiting, and unless it is for the frame rate limit or a screen that gets
     * a picture every time, it waits for the card. The card's own time does not say so by itself, as it cannot be
     * timed while it hands the picture over.
     */
    public Limit limit() {
        LaneProfile frame = lane(Lane.FRAME);
        double millis = millisPerRun(Lane.FRAME), card = millisPerRun(Lane.GRAPHICS_CARD);
        if (frame == null || millis == 0 || card == 0) return Limit.UNKNOWN;

        Node pause = frame.total().find(FRAME_RATE_PAUSE);
        if (pause != null && pause.millis() / frame.runs() > 0.05 * millis) return Limit.FRAME_RATE;
        if (drawingWork() > BOUND * millis) return card > BOUND * millis ? Limit.BOTH : Limit.PROCESSOR;
        return millis < 1.1 * screen ? Limit.SCREEN : Limit.GRAPHICS_CARD;
    }

    /** Name of the scope in which the drawing thread sleeps so as not to pass the highest frame rate. */
    public static final String FRAME_RATE_PAUSE = "frame rate limit";
}