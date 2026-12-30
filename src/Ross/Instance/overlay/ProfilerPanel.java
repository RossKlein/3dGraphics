package Ross.Instance.overlay;

import Ross.Modules.JobModule;
import Ross.Modules.profile.Lane;
import Ross.Modules.profile.Profile;
import Ross.Modules.profile.ProfileJson;
import Ross.Modules.profile.Profiler;
import Ross.Modules.ui.RmlUi;

import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Shows what the {@link Profiler} has found along the bottom of the screen: flame graphs of the drawing thread, the
 * graphics card and the update thread, and below the drawing thread, to its scale, when the workers' jobs run.
 * It only reads: the measuring goes on without it.
 *
 * <p>While it is live the graphs follow the newest results. Held still, they can be pointed at: a click copies all
 * that is known about a box, a right click makes the box as wide as the screen.
 *
 * <p>{@code res/ui/profiler.rml} is the part at the top, which stays loaded. Each lane is a small document that is
 * replaced when it changes, one lane a frame. GL thread only.
 */
final class ProfilerPanel {

    private static final int    MARGIN = 14, PADDING = 10;
    private static final int    HEAD   = 64;    // pixels of the part above the lanes, as in profiler.rml
    private static final int    TITLE  = 20, ROW = 17, GAP = 6;
    private static final String MODEL  = "profiler";

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss");

    private enum State { OFF, LIVE, HELD }

    /** A lane as it is on the screen. */
    private static final class Shown {
        Graph      graph;
        long       runs;    // that times are divided by
        int        top;
        int        rows;    // the most there have been, so that nothing jumps about
        long       document;
    }

    private final JobModule        engine;
    private final RmlUi            rmlUi;
    private final Supplier<String> where;
    private final long             head;

    private State   state = State.OFF;
    private Profile profile;
    private boolean slowest;
    private int     width, height;

    private final Map<Lane, Shown> lanes   = new EnumMap<>(Lane.class);
    private final Deque<Lane>      changed = new ArrayDeque<>();

    /** The lane that is not shown whole, or null, and the names that lead to what fills its width instead. */
    private Lane         zoomLane;
    private List<String> zoom = List.of();

    private Graph.Box pointed;
    private int       pointedX;
    private boolean leftWasDown, rightWasDown;

    /** @param where the world and place that a copied text is to mention */
    ProfilerPanel(JobModule engine, RmlUi rmlUi, Supplier<String> where) {
        this.engine = engine;
        this.rmlUi  = rmlUi;
        this.where  = where;
        rmlUi.createDataModel(MODEL, new String[] {"pointed"},
                new String[] {"limit", "overview", "detail", "hint", "top", "boxLeft", "boxTop", "boxWidth"});
        // A style binding is read even while its panel is hidden, and an empty length is not valid.
        for (String length : new String[] {"top", "boxLeft", "boxTop", "boxWidth"}) set(length, "0px");
        head = rmlUi.loadDocument("res/ui/profiler.rml");
        if (head != 0) rmlUi.hideDocument(head);
    }

    boolean isOpen() { return state != State.OFF; }

    boolean isHeld() { return state == State.HELD; }

    // ---- What the keys do --------------------------------------------------

    void open() {
        Profiler.setDetailed(true);
        restart();
        if (head != 0) rmlUi.showDocument(head);
    }

    /** Measures anew from now on, live. */
    void restart() {
        Profiler.restart();
        state = State.LIVE;
        clear();
        set("limit", "Measuring\u2026");
        set("hint", "Enter: hold still to click and copy  |  Tab: average / slowest  |  Backspace: start over");
    }

    /** Stops following the newest results, and keeps the ones on the screen in a file too. */
    void hold() {
        state = State.HELD;
        leftWasDown = rightWasDown = true;    // a button that is already down is not a click
        set("hint", "Click: copy  |  Right click: zoom in, on the top box out  |  Tab: average / slowest"
                + "  |  Enter: close");
        if (profile == null) return;
        Path file = Path.of("profiles", "profile-" + STAMP.format(LocalDateTime.now()) + ".json");
        try {
            ProfileJson.write(profile, file);
            set("detail", "Saved as " + file);
        } catch (IOException e) {
            set("detail", "Could not save " + file + ": " + e.getMessage());
        }
    }

    void close() {
        state = State.OFF;
        Profiler.setDetailed(false);
        clear();
        if (head != 0) rmlUi.hideDocument(head);
    }

    void switchSlowest() {
        slowest  = !slowest;
        zoomLane = null;
        for (Shown lane : lanes.values()) lane.rows = 0;
        layOut();
    }

    private void clear() {
        profile  = null;
        zoomLane = null;
        for (Shown lane : lanes.values()) close(lane);
        lanes.clear();
        changed.clear();
        point(null, null, 0);
        set("overview", "");
        set("detail", "");
        place();
    }

    // ---- Each frame --------------------------------------------------------

    void update(int screenWidth, int screenHeight) {
        if (state == State.OFF) return;
        boolean resized = width != screenWidth || height != screenHeight;
        width  = screenWidth;
        height = screenHeight;
        if (resized) place();

        Profile latest = Profiler.latest();
        boolean newer  = state == State.LIVE && latest != profile && !latest.lanes().isEmpty();
        if (newer) {
            profile = latest;
            set("limit", ProfileText.limit(profile));
            set("overview", ProfileText.overview(profile));
        }
        if (newer || resized) layOut();
        if (!changed.isEmpty()) show(changed.poll());
        if (state == State.HELD) mouse();
    }

    private void mouse() {
        int x = (int) engine.inputHandler.getXcursor() - MARGIN - PADDING;
        int y = (int) engine.inputHandler.getYcursor();
        Lane           over = null;
        Graph.Box      box  = null;
        for (Map.Entry<Lane, Shown> entry : lanes.entrySet()) {
            int down = y - entry.getValue().top - TITLE;
            if (down < 0 || down >= entry.getValue().rows * ROW) continue;
            over = entry.getKey();
            box  = entry.getValue().graph.at(x, down / ROW);
        }
        if (box != pointed || box != null && x != pointedX) point(over, box, x);

        boolean left  = engine.inputHandler.isButtonDown(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        boolean right = engine.inputHandler.isButtonDown(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        boolean leftClick = left && !leftWasDown, rightClick = right && !rightWasDown;
        leftWasDown  = left;
        rightWasDown = right;
        if (box == null) return;
        if (leftClick)       copy(over, box);
        else if (rightClick) zoom(over, box);
    }

    private void copy(Lane which, Graph.Box box) {
        Profile.LaneProfile lane = profile.lane(which);
        GLFW.glfwSetClipboardString(engine.window.getWindowId(),
                ProfileText.details(box, profile, lane, ofSlowest(lane), lanes.get(which).graph.note(box, pointedX),
                        where.get()));
        set("detail", "Copied: " + box.node().name());
    }

    private void zoom(Lane which, Graph.Box box) {
        if (which == Lane.WORKERS) return;    // it goes by the frame, whatever is looked at
        List<String> path = box.path().stream().map(Profile.Node::name).toList();
        // The box that is already as wide as it can be leads back out.
        if (box.row() == 0) path = path.subList(0, path.size() - 1);
        zoomLane = path.size() < 2 ? null : which;
        zoom     = path;
        layOut();
    }

    /** Frames the box under the mouse, or none, and says what it is. */
    private void point(Lane which, Graph.Box box, int x) {
        pointed  = box;
        pointedX = x;
        rmlUi.setModelFloat(MODEL, "pointed", box == null ? 0 : 1);
        if (box == null) return;
        Shown lane = lanes.get(which);
        set("boxLeft", MARGIN + PADDING + box.x() - 1 + "px");
        set("boxTop", lane.top + TITLE + box.row() * ROW - 1 + "px");
        set("boxWidth", box.width() + 1 + "px");
        set("detail", ProfileText.line(box, profile.lane(which), lane.runs, lane.graph.note(box, x)));
    }

    // ---- Laying out --------------------------------------------------------

    private boolean ofSlowest(Profile.LaneProfile lane) {
        return slowest && lane.slowest() != null;
    }

    /** Works out every lane anew, to be put on the screen over the next frames. */
    private void layOut() {
        if (profile == null) return;
        point(null, null, 0);
        // Frames and the graphics card to one scale, so that they can be compared by eye.
        double drawing = Math.max(millis(Lane.FRAME), millis(Lane.GRAPHICS_CARD));
        for (Profile.LaneProfile lane : profile.lanes()) {
            Shown shown = lanes.computeIfAbsent(lane.lane(), l -> new Shown());
            shown.runs  = ofSlowest(lane) ? 1 : Math.max(1, lane.runs());
            Profile.Node       first = ofSlowest(lane) ? lane.slowest() : lane.total();
            List<Profile.Node> path  = lane.lane() == zoomLane ? zoomed(first) : List.of(first);
            boolean draws = lane.lane() == Lane.FRAME || lane.lane() == Lane.GRAPHICS_CARD;
            double  scale = draws && path.size() == 1 ? drawing * shown.runs : path.get(path.size() - 1).millis();
            shown.graph = lane.lane() == Lane.WORKERS && drawing > 0 ? jobs(first, drawing)
                                                       : new FlameGraph(path, scale, shown.runs, graphWidth());
            shown.rows  = Math.max(shown.rows, shown.graph.rows());
            if (!changed.contains(lane.lane())) changed.add(lane.lane());
        }
        place();
    }

    private Graph jobs(Profile.Node all, double drawing) {
        double frame = millis(Lane.FRAME);
        if (slowFrame()) return new JobTimeline(profile.spans(), all, frame, drawing, graphWidth());
        Profile.LaneProfile frames = profile.lane(Lane.FRAME);
        return new JobBands(profile, all, frames == null ? 1 : frames.runs(), frame, drawing, graphWidth());
    }

    private boolean slowFrame() {
        return slowest && profile.lane(Lane.FRAME) != null;
    }

    /** Milliseconds of the run on show, 0 without one. */
    private double millis(Lane which) {
        Profile.LaneProfile lane = profile.lane(which);
        if (lane == null) return 0;
        return ofSlowest(lane) ? lane.slowest().millis() : profile.millisPerRun(which);
    }

    /** From the lane's first scope to the one zoomed in on, or as far as it can still be found. */
    private List<Profile.Node> zoomed(Profile.Node first) {
        List<Profile.Node> path = new ArrayList<>(List.of(first));
        for (String name : zoom.subList(1, zoom.size())) {
            Profile.Node next = null;
            for (Profile.Node child : path.get(path.size() - 1).children()) {
                if (child.name().equals(name)) next = child;
            }
            if (next == null) break;
            path.add(next);
        }
        return path;
    }

    /** Of every lane, so that they stay above one another; the jobs' table is beside them. */
    private int graphWidth() { return Math.max(100, width - 2 * (MARGIN + PADDING) - JobBands.TABLE); }

    /** Stacks the lanes up from the bottom of the screen. */
    private void place() {
        int at = height - MARGIN;
        for (Shown lane : lanes.values()) at -= laneHeight(lane);
        set("top", at - HEAD + "px");
        for (Shown lane : lanes.values()) {
            lane.top = at;
            at += laneHeight(lane);
        }
    }

    private static int laneHeight(Shown lane) { return TITLE + lane.rows * ROW + GAP; }

    private void show(Lane which) {
        Shown               shown = lanes.get(which);
        Profile.LaneProfile lane  = profile.lane(which);
        if (lane == null) return;
        String title = FlameGraph.escaped(ProfileText.title(profile, lane, ofSlowest(lane), slowFrame()));
        long document = rmlUi.loadDocumentFromMemory("""
                <rml><head>
                <link type="text/rcss" href="/res/ui/style.rcss"/>
                <link type="text/rcss" href="/res/ui/profiler.rcss"/>
                </head><body>
                <div class="lane" style="top:%dpx;height:%dpx;"><p class="lane-title">%s</p><div class="graph">
                %s</div></div>
                </body></rml>
                """.formatted(shown.top, laneHeight(shown), title, shown.graph.rml(shown.runs, ROW)));
        if (document == 0) return;
        rmlUi.showDocument(document);
        close(shown);
        shown.document = document;
    }

    private void close(Shown lane) {
        if (lane.document != 0) rmlUi.closeDocument(lane.document);
        lane.document = 0;
    }

    private void set(String name, String value) {
        rmlUi.setModelString(MODEL, name, value);
    }
}
