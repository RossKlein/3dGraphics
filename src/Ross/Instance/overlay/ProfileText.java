package Ross.Instance.overlay;

import Ross.Modules.profile.Kind;
import Ross.Modules.profile.Lane;
import Ross.Modules.profile.Profile;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static Ross.Instance.overlay.FlameGraph.millis;

/** A profile in words, for the screen and the clipboard. */
final class ProfileText {

    private ProfileText() { }

    static String limit(Profile profile) {
        return switch (profile.limit()) {
            case UNKNOWN       -> "Measuring\u2026";
            case FRAME_RATE    -> "Held back by the frame rate limit";
            case PROCESSOR     -> "Held back by the processor (drawing thread)";
            case GRAPHICS_CARD -> "Held back by the graphics card";
            case BOTH          -> "Processor and graphics card both full";
            case SCREEN        -> "Waiting for the screen (v-sync)";
        };
    }

    static String overview(Profile profile) {
        double frame = profile.millisPerRun(Lane.FRAME);
        if (frame == 0) return "";
        return String.format(Locale.ROOT,
                "%.1f ms a frame (%.0f FPS), drawing thread works %.1f ms, graphics card %.1f ms",
                frame, 1000 / frame, profile.drawingWork(), profile.millisPerRun(Lane.GRAPHICS_CARD));
    }

    /**
     * The line above a lane.
     *
     * @param slowest   whether the lane shows its slowest run
     * @param slowFrame whether the workers' lane shows the slowest frame
     */
    static String title(Profile profile, Profile.LaneProfile lane, boolean slowest, boolean slowFrame) {
        String time = slowest ? "slowest %s " + millis(lane.slowest().millis())
                              : "average %s " + millis(lane.total().millis() / Math.max(1, lane.runs()));
        return switch (lane.lane()) {
            case FRAME         -> "DRAWING THREAD: " + time.formatted("frame");
            case GRAPHICS_CARD -> "GRAPHICS CARD: " + time.formatted("frame") + (slowest ? " of its own" : "") + ", to the same scale";
            case TICK          -> "UPDATE THREAD: " + time.formatted("tick")
                    + String.format(Locale.ROOT, " of work, %.0f ticks a second, asleep %.1f%% of the time",
                    lane.runs() / profile.seconds(), 100 - lane.total().millis() / (10 * profile.seconds()));
            case WORKERS       -> (slowFrame ? "JOBS in the slowest frame, where they ran"
                                                     : "JOBS under the frame, brighter where more of them run")
                    + "; " + lane.threads() + " workers busy " + busy(lane) + "; " + gauges(profile);
        };
    }

    private static String busy(Profile.LaneProfile lane) {
        return lane.busy().stream().map(share -> Math.round(100 * share) + "%").collect(Collectors.joining(", "));
    }

    private static String gauges(Profile profile) {
        return profile.gauges().stream()
                .map(g -> String.format(Locale.ROOT, "%s: %.0f on average, %d at most", g.name(), g.average(), g.most()))
                .collect(Collectors.joining("; "));
    }

    /** One line about a box, with times divided by {@code runs}. */
    static String line(Graph.Box box, Profile.LaneProfile lane, long runs, String note) {
        Profile.Node node = box.node();
        String text = node.name() + ":  " + millis(node.millis() / runs) + share(node, box.path().get(0))
                + ", itself " + millis(node.own() / runs)
                + (lane.runs() > 0 ? String.format(Locale.ROOT, ", %.2f calls", (double) node.calls() / runs)
                                   : ", " + node.calls() + " times, each " + millis(each(node.millis(), node)))
                + ", longest " + millis(node.longest());
        if (node.kind() == Kind.JOB) text += ", queued " + millis(each(node.waited(), node));
        return note.isEmpty() ? text : text + "  |  " + note;
    }

    private static double each(double sum, Profile.Node node) {
        return sum / Math.max(1, node.calls());
    }

    private static String share(Profile.Node node, Profile.Node of) {
        return String.format(Locale.ROOT, " (%.1f%%)", of.millis() == 0 ? 0 : 100 * node.millis() / of.millis());
    }

    /**
     * Everything known about a box, to be pasted somewhere else.
     *
     * @param slowest whether the box is of the slowest run
     * @param note    more about the box, or ""
     * @param where   the world and the place in it
     */
    static String details(Graph.Box box, Profile profile, Profile.LaneProfile lane, boolean slowest, String note,
                          String where) {
        Profile.Node node = box.node();
        boolean each = lane.runs() > 0;
        long    runs = slowest || !each ? 1 : lane.runs();
        String  run  = each ? (slowest ? "in the slowest " : "per average ") + lane.lane().run
                            : String.format(Locale.ROOT, "in %.1f s", profile.seconds());
        StringBuilder out = new StringBuilder();
        line(out, "[profile] " + node.name() + " (" + node.kind().name().toLowerCase(Locale.ROOT) + ")");
        line(out, "path: " + box.path().stream().map(Profile.Node::name).collect(Collectors.joining(" > ")));
        line(out, "thread: " + switch (lane.lane()) {
            case FRAME         -> "drawing thread";
            case GRAPHICS_CARD -> "graphics card";
            case TICK          -> "update thread";
            case WORKERS       -> lane.threads() + " worker threads together";
        });
        line(out, "time: " + millis(node.millis() / runs) + " " + run + share(node, box.path().get(0))
                + ", itself " + millis(node.own() / runs));
        line(out, String.format(Locale.ROOT, "calls: %.2f ", (double) node.calls() / runs) + run
                + ", each " + millis(each(node.millis(), node)) + ", longest ever " + millis(node.longest()));
        if (each) {
            line(out, "begins: " + millis(node.start()) + " into " + (slowest ? "that " : "the ") + lane.lane().run
                    + (slowest ? "" : ", on average"));
        }
        if (!note.isEmpty()) line(out, "here: " + note);
        // Waiting is not kept for the slowest run by itself.
        if (node.kind() == Kind.JOB && !slowest) {
            line(out, "queued before running: " + millis(each(node.waited(), node)) + " on average, longest "
                    + millis(node.longestWait()));
        }
        if (!node.children().isEmpty()) {
            line(out, "inside:");
            List<Profile.Node> most = node.children().stream()
                    .sorted(Comparator.comparingDouble(Profile.Node::millis).reversed()).limit(12).toList();
            for (Profile.Node child : most) {
                line(out, "  " + child.name() + "  " + millis(child.millis() / runs) + share(child, node)
                        + String.format(Locale.ROOT, ", %.2f calls", (double) child.calls() / runs));
            }
        }
        line(out, "game: " + overview(profile) + ". " + limit(profile));
        Profile.LaneProfile workers = profile.lane(Lane.WORKERS);
        if (workers != null) {
            line(out, "workers: " + workers.threads() + ", busy " + busy(workers) + "; " + gauges(profile));
        }
        line(out, String.format(Locale.ROOT, "measured: %.1f s", profile.seconds())
                + (each ? ", " + lane.runs() + " " + lane.lane().run + "s" : ""));
        line(out, "where: " + where);
        return out.toString();
    }

    private static void line(StringBuilder out, String text) {
        out.append(text).append('\n');
    }
}
