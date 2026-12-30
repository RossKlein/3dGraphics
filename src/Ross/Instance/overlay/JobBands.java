package Ross.Instance.overlay;

import Ross.Modules.profile.Profile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static Ross.Instance.overlay.FlameGraph.escaped;
import static Ross.Instance.overlay.FlameGraph.millis;

/**
 * When in an average frame jobs run: a row for each kind of job, brighter at the moments at which more of them are
 * running. One that always runs at the same moment is a sharp block, one that has nothing to do with the frame an even
 * band. How long they take cannot be seen from that, and stands in a table to the right.
 */
final class JobBands implements Graph {

    static final int TABLE = 450;    // pixels, the gap before it included

    private static final int      MOST_ROWS = 10;
    /** RmlUi frees 256 pieces of geometry a frame, and the table takes some of them. */
    private static final int      MOST_PIECES = 150;
    private static final int      GAP = 12, NAME = 190, COLUMN = 62;
    private static final String[] HEADS = {"average", "longest", "queued", "per frame"};

    private record Piece(int row, int from, int to, int shade) { }

    private final List<Box>          boxes  = new ArrayList<>();
    private final List<Profile.Band> bands  = new ArrayList<>();
    private final List<Piece>        pieces = new ArrayList<>();
    private final double scale;
    private final int    width;
    private final long   frames;

    /**
     * @param frame  milliseconds of an average frame
     * @param millis that {@code width} stands for
     * @param width  pixels, without the table
     */
    JobBands(Profile profile, Profile.Node all, long frames, double frame, double millis, int width) {
        this.width  = width;
        this.frames = Math.max(1, frames);
        scale = width / millis;
        List<Profile.Node> most = all.children().stream()
                .sorted(Comparator.comparingDouble(Profile.Node::millis).reversed()).limit(MOST_ROWS).toList();
        for (Profile.Node job : most) {
            boxes.add(new Box(List.of(all, job), 0, boxes.size(), width + TABLE, 0));
            bands.add(profile.band(job.name()));
        }
        int whole = (int) Math.round(Math.min(frame, millis) * scale);
        for (int cells = 64; cells >= 8; cells /= 2) {
            pieces.clear();
            for (int row = 0; row < bands.size(); row++) cut(row, whole, cells);
            if (pieces.size() <= MOST_PIECES) break;
        }
    }

    /** Neighbours of the same shade become one piece. */
    private void cut(int row, int whole, int cells) {
        int from = 0, shade = -1;
        for (int i = 0; i <= cells; i++) {
            int at  = whole * i / cells;
            int now = i == cells ? -1 : shade(running(bands.get(row), at / scale, whole * (i + 1) / cells / scale));
            if (now == shade) continue;
            if (shade >= 0) pieces.add(new Piece(row, from, at, shade));
            from  = at;
            shade = now;
        }
    }

    /** How many of a kind are running between two moments, on average. */
    private static double running(Profile.Band band, double from, double to) {
        if (band == null) return 0;
        int first = (int) (from / Profile.BIN_MILLIS);
        int last  = Math.min(band.running().length, Math.max(first + 1, (int) (to / Profile.BIN_MILLIS)));
        double sum = 0;
        for (int i = first; i < last; i++) sum += band.running()[i];
        return last <= first ? 0 : sum / (last - first);
    }

    private static int shade(double running) {
        return running < 0.01 ? -1 : running < 0.05 ? 0 : running < 0.15 ? 1 : running < 0.4 ? 2 : running < 1 ? 3 : 4;
    }

    @Override
    public List<Box> boxes() { return boxes; }

    @Override
    public int rows() { return boxes.size(); }

    @Override
    public String note(Box box, int x) {
        double at = x / scale;
        if (x >= width) return "";
        return String.format(Locale.ROOT, "%.2f of them running %.1f ms into the frame",
                running(bands.get(box.row()), at, at), at);
    }

    @Override
    public String rml(long runs, int height) {
        StringBuilder rml = new StringBuilder();
        for (Piece piece : pieces) {
            rml.append("<div class=\"box own").append(piece.shade).append("\" style=\"left:").append(piece.from)
               .append("px;top:").append(piece.row * height).append("px;width:").append(piece.to - piece.from)
               .append("px;\"></div>\n");
        }
        for (int i = 0; i < HEADS.length; i++) cell(rml, "head", i, -height, HEADS[i]);
        for (Box box : boxes) {
            Profile.Node job = box.node();
            int  top   = box.row() * height;
            long calls = Math.max(1, job.calls());
            text(rml, "cell", width + GAP, top, NAME, FlameGraph.cut(job.name(), NAME / 6));
            cell(rml, "cell", 0, top, millis(job.millis() / calls));
            cell(rml, "cell", 1, top, millis(job.longest()));
            cell(rml, "cell", 2, top, millis(job.waited() / calls));
            cell(rml, "cell", 3, top, String.format(Locale.ROOT, "%.2f", (double) job.calls() / frames));
        }
        return rml.toString();
    }

    private void cell(StringBuilder rml, String type, int column, int top, String text) {
        text(rml, type, width + GAP + NAME + column * COLUMN, top, COLUMN, text);
    }

    private static void text(StringBuilder rml, String type, int left, int top, int width, String text) {
        rml.append("<div class=\"").append(type).append("\" style=\"left:").append(left).append("px;top:").append(top)
           .append("px;width:").append(width).append("px;\">").append(escaped(text)).append("</div>\n");
    }
}
