package Ross.Modules.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** A {@link Profile} as a JSON file: every scope has a name, its milliseconds as {@code value}, and children. */
public final class ProfileJson {

    private ProfileJson() { }

    public static void write(Profile profile, Path file) throws IOException {
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        Files.writeString(file, text(profile));
    }

    static String text(Profile profile) {
        StringBuilder out = new StringBuilder("{");
        number(out, "seconds", profile.seconds()).append(",\n");
        string(out, "limit", profile.limit().name()).append(",\n\"gauges\":[");
        String comma = "";
        for (Profile.Gauge gauge : profile.gauges()) {
            string(out.append(comma).append('{'), "name", gauge.name()).append(',');
            number(out, "average", gauge.average()).append(',');
            number(out, "most", gauge.most()).append('}');
            comma = ",";
        }
        out.append("],\n\"lanes\":[");
        comma = "\n";
        for (Profile.LaneProfile lane : profile.lanes()) {
            string(out.append(comma).append('{'), "lane", lane.lane().name()).append(',');
            number(out, "threads", lane.threads()).append(',');
            number(out, "runs", lane.runs()).append(",\"busy\":[");
            for (int i = 0; i < lane.busy().size(); i++) {
                out.append(i == 0 ? "" : ",").append(String.format(Locale.ROOT, "%.4f", lane.busy().get(i)));
            }
            node(out.append("],\n \"total\":"), lane.total(), 1);
            if (lane.slowest() != null) node(out.append(",\n \"slowest\":"), lane.slowest(), 1);
            out.append('}');
            comma = ",\n";
        }
        out.append("\n],\n\"binMillis\":").append(Profile.BIN_MILLIS).append(",\n\"bands\":[");
        comma = "\n";
        for (Profile.Band band : profile.bands()) {
            string(out.append(comma).append('{'), "name", band.name()).append(",\"running\":[");
            for (int i = 0; i < band.running().length; i++) {
                out.append(i == 0 ? "" : ",").append(String.format(Locale.ROOT, "%.3f", band.running()[i]));
            }
            out.append("]}");
            comma = ",\n";
        }
        out.append("\n],\n\"slowestFrameJobs\":[");
        comma = "\n";
        for (Profile.Span span : profile.spans()) {
            string(out.append(comma).append('{'), "name", span.name()).append(',');
            number(out, "start", span.start()).append(',');
            number(out, "millis", span.millis()).append(',');
            number(out, "waited", span.waited()).append(",\"running\":").append(span.running()).append('}');
            comma = ",\n";
        }
        return out.append("\n]}\n").toString();
    }

    private static void node(StringBuilder out, Profile.Node node, int depth) {
        string(out.append('{'), "name", node.name()).append(',');
        string(out, "kind", node.kind().name()).append(',');
        number(out, "start", node.start()).append(',');
        number(out, "value", node.millis()).append(',');
        number(out, "own", node.own()).append(',');
        number(out, "calls", node.calls()).append(',');
        number(out, "longest", node.longest()).append(',');
        number(out, "waited", node.waited()).append(',');
        number(out, "longestWait", node.longestWait()).append(",\"children\":[");
        for (int i = 0; i < node.children().size(); i++) {
            out.append(i == 0 ? "\n" : ",\n").append(" ".repeat(depth + 1));
            node(out, node.children().get(i), depth + 1);
        }
        out.append("]}");
    }

    private static StringBuilder number(StringBuilder out, String key, double value) {
        return out.append('"').append(key).append("\":").append(String.format(Locale.ROOT, "%.4f", value));
    }

    private static StringBuilder number(StringBuilder out, String key, long value) {
        return out.append('"').append(key).append("\":").append(value);
    }

    private static StringBuilder string(StringBuilder out, String key, String value) {
        out.append('"').append(key).append("\":\"");
        for (char c : value.toCharArray()) {
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c < ' ')          out.append(String.format("\\u%04x", (int) c));
            else                       out.append(c);
        }
        return out.append('"');
    }
}