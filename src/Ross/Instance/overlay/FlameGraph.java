package Ross.Instance.overlay;

import Ross.Modules.profile.Kind;
import Ross.Modules.profile.Profile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * One thread or the graphics card: what a scope contains lies below it, a box is as wide as its time and lies where in
 * the frame it usually begins. Scopes that take turns from frame to frame are moved apart as far as they must be.
 */
final class FlameGraph implements Graph {

    /** Narrower ones could not be told apart or hit. */
    private static final int LEAST_WIDTH = 3;
    /** RmlUi frees 256 pieces of geometry a frame, and a box with its text is two. */
    private static final int MOST_BOXES  = 110;

    private final List<Box> boxes = new ArrayList<>();
    private final int graphWidth;
    private int rows;

    /**
     * @param path   to the scope to begin with
     * @param millis that the whole width stands for
     * @param runs   that times are divided by
     * @param width  pixels
     */
    FlameGraph(List<Profile.Node> path, double millis, long runs, int width) {
        graphWidth = width;
        if (millis > 0) add(path, width / millis, runs);
    }

    @Override
    public List<Box> boxes() { return boxes; }

    @Override
    public int rows() { return rows; }

    /** Row by row, so that what is left out when there are too many boxes is the deepest. */
    private void add(List<Profile.Node> first, double scale, long runs) {
        List<List<Profile.Node>> row    = List.of(first);
        List<Double>             starts = List.of(0.0);
        while (!row.isEmpty()) {
            List<List<Profile.Node>> next       = new ArrayList<>();
            List<Double>             nextStarts = new ArrayList<>();
            boolean any = false;
            for (int i = 0; i < row.size(); i++) {
                List<Profile.Node> path = row.get(i);
                Profile.Node       node = path.get(path.size() - 1);
                double x     = starts.get(i);
                int    left  = (int) Math.round(x);
                int    width = (int) Math.round(x + node.millis() * scale) - left;
                if (width < LEAST_WIDTH || boxes.size() >= MOST_BOXES) continue;
                boxes.add(new Box(path, left, rows, width, node.own() * scale));
                any = true;
                List<Profile.Node> children = node.children().stream()
                        .sorted(Comparator.comparingDouble(Profile.Node::start)).toList();
                double[] at = places(node, children, x, scale, runs);
                for (int c = 0; c < at.length; c++) {
                    List<Profile.Node> longer = new ArrayList<>(path);
                    longer.add(children.get(c));
                    next.add(longer);
                    nextStarts.add(at[c]);
                }
            }
            if (any) rows++;
            row    = next;
            starts = nextStarts;
        }
    }

    /** Where the children go: at their own times, but one after the other and within the scope that contains them. */
    private static double[] places(Profile.Node node, List<Profile.Node> children, double x, double scale, long runs) {
        double[] at = new double[children.size()];
        double free = x;
        for (int i = 0; i < at.length; i++) {
            at[i] = Math.max(free, x + (children.get(i).start() - node.start()) * runs * scale);
            free  = at[i] + children.get(i).millis() * scale;
        }
        double end = x + node.millis() * scale;
        for (int i = at.length - 1; i >= 0; i--) {
            at[i] = Math.max(x, Math.min(at[i], end - children.get(i).millis() * scale));
            end   = at[i];
        }
        return at;
    }

    // ---- As RML ------------------------------------------------------------

    @Override
    public String rml(long runs, int height) {
        StringBuilder rml = new StringBuilder();
        for (Box box : boxes) {
            Profile.Node node = box.node();
            rml.append("<div class=\"box ").append(shade(node, box.own() / graphWidth)).append("\" style=\"left:")
               .append(box.x()).append("px;top:").append(box.row() * height).append("px;width:")
               .append(box.width() - 1).append("px;\">").append(escaped(label(node, runs, (box.width() - 8) / 6)))
               .append("</div>\n");
        }
        return rml.toString();
    }

    /** What fits of the name and the time. A letter is about 6 pixels wide; the box cuts off what still sticks out. */
    private static String label(Profile.Node node, long runs, int letters) {
        String whole = node.name() + "  " + millis(node.millis() / runs);
        return whole.length() <= letters ? whole : cut(node.name(), letters);
    }

    /** As much of a name as fits. */
    static String cut(String name, int letters) {
        if (letters < 3) return "";
        return name.length() <= letters ? name : name.substring(0, letters - 1) + "\u2026";
    }

    /** Waiting is grey; anything else is the brighter the more of the graph is its own time. */
    private static String shade(Profile.Node node, double own) {
        if (node.kind() == Kind.WAIT) return "wait";
        return own < 0.01 ? "own0" : own < 0.04 ? "own1" : own < 0.10 ? "own2" : own < 0.25 ? "own3" : "own4";
    }

    static String escaped(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static String millis(double millis) {
        if (millis >= 10_000) return String.format(Locale.ROOT, "%.1f s", millis / 1000);
        return String.format(Locale.ROOT, millis >= 100 ? "%.0f ms" : millis >= 1 ? "%.1f ms" : "%.2f ms", millis);
    }
}
