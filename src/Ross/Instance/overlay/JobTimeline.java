package Ross.Instance.overlay;

import Ross.Modules.profile.Kind;
import Ross.Modules.profile.Profile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static Ross.Instance.overlay.FlameGraph.escaped;
import static Ross.Instance.overlay.FlameGraph.millis;

/**
 * The jobs that ran during the slowest frame, each where it ran. Which worker had it is not told: jobs that overlap
 * lie in different rows, no more than needed. What ran before or after the frame as well is cut off at its edge.
 */
final class JobTimeline implements Graph {

    private static final int LEAST_WIDTH = 3;
    private static final int MOST_BOXES  = 110;    // as in FlameGraph

    private final List<Box>              boxes = new ArrayList<>();
    private final Map<Box, Profile.Span> spans = new IdentityHashMap<>();
    private final double frame;
    private int rows;

    /**
     * @param frame  milliseconds of the slowest frame
     * @param millis that {@code width} stands for
     * @param width  pixels
     */
    JobTimeline(List<Profile.Span> jobs, Profile.Node all, double frame, double millis, int width) {
        this.frame = frame;
        double       scale = width / millis;
        List<Double> free  = new ArrayList<>();    // from when on each row is
        for (Profile.Span job : jobs.stream().sorted(Comparator.comparingDouble(Profile.Span::start)).toList()) {
            double from = Math.max(0, job.start()), to = Math.min(frame, job.start() + job.millis());
            int left = (int) Math.round(from * scale), wide = (int) Math.round(to * scale) - left;
            if (wide < LEAST_WIDTH || boxes.size() >= MOST_BOXES) continue;
            int row = 0;
            while (row < free.size() && free.get(row) > from) row++;
            if (row == free.size()) free.add(to);
            else                    free.set(row, to);
            Profile.Node kind = all.find(job.name());
            if (kind == null) {
                kind = new Profile.Node(job.name(), Kind.JOB, 0, job.millis(), 1, job.millis(), job.waited(),
                        job.waited(), List.of());
            }
            Box box = new Box(List.of(all, kind), left, row, wide, 0);
            boxes.add(box);
            spans.put(box, job);
        }
        rows = free.size();
    }

    @Override
    public List<Box> boxes() { return boxes; }

    @Override
    public int rows() { return rows; }

    @Override
    public String note(Box box, int x) {
        Profile.Span job = spans.get(box);
        double end = job.start() + job.millis();
        return "this one took " + millis(job.millis()) + (job.running() ? " so far" : "")
                + (job.start() < 0 ? ", began " + millis(-job.start()) + " before the frame"
                                   : ", began " + millis(job.start()) + " into the frame")
                + (end > frame ? ", ended " + millis(end - frame) + " after it" : "")
                + ", had queued " + millis(job.waited());
    }

    @Override
    public String rml(long runs, int height) {
        StringBuilder rml = new StringBuilder();
        for (Box box : boxes) {
            String time  = millis(spans.get(box).millis());
            String label = box.node().name() + "  " + time;
            int    fits  = (box.width() - 8) / 6;
            rml.append("<div class=\"box own2\" style=\"left:").append(box.x()).append("px;top:")
               .append(box.row() * height).append("px;width:").append(box.width() - 1).append("px;\">")
               .append(escaped(label.length() <= fits ? label : FlameGraph.cut(box.node().name(), fits)))
               .append("</div>\n");
        }
        return rml.toString();
    }
}
