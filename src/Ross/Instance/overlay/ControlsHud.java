package Ross.Instance.overlay;

import Ross.Instance.Worlds;
import Ross.Instance.features.accents.AccentGalleryFeature;
import Ross.Instance.features.grass.GrassGalleryFeature;
import Ross.Instance.features.rocks.StoneGalleryFeature;
import Ross.Instance.features.trees.ForestFeature;
import Ross.Instance.features.trees.TreeGalleryFeature;
import Ross.Instance.features.trees.Versions;
import Ross.Modules.weather.Weather;
import Ross.Modules.JobModule;
import Ross.Modules.math.Vec3f;
import Ross.Modules.profile.Profiler;
import Ross.Modules.render.GpuScope;
import Ross.Modules.physics.Colliders;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.scene.Scene;
import Ross.Modules.scene.SceneManager;
import Ross.Modules.space.SpacePath;
import Ross.Modules.ui.RmlUi;
import Ross.Modules.view.MovementController;
import Ross.Modules.view.Sequence;
import Ross.Modules.view.WorldClock;

import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * UI overlay — RmlUi live stats and the loading bar of a world on its way.
 * When paused (Esc), swaps the first for the {@link PauseMenu}, which lists the controls too,
 * shows the normal cursor, and forwards mouse input to RmlUi.
 *
 * Time-of-day controls (work in both play and pause):
 *   -   decrease by 15 minutes
 *   =   increase by 15 minutes
 *
 * F6 turns the sun's shadows off and on. F9 goes through the ways of smoothing the picture, K through the kinds of weather.
 *
 * Enter shows the {@link ProfilerPanel}, holds it still with the game paused, and hides it again; Tab and Backspace
 * are its keys too.
 */
public class ControlsHud implements RenderFeature {

    private final JobModule    engine;
    private final SceneManager scenes;

    private RmlUi     rmlUi       = null;
    private long      liveDoc     = 0;
    private PauseMenu pauseMenu   = null;
    private ProfilerPanel profiler = null;

    /** What is up, which lags a clock changed by someone else. */
    private record Shown(boolean cursor, boolean menu, boolean live) { }
    private Shown shown = new Shown(false, false, true);

    private boolean escWasDown   = false;
    private boolean minusWasDown = false;
    private boolean equalWasDown = false;
    private boolean f6WasDown    = false;
    private boolean f9WasDown    = false;
    private boolean kWasDown     = false;
    private boolean enterWasDown = false;
    private boolean tabWasDown   = false;
    private boolean backWasDown  = false;

    // FPS is the count over each half second: steady enough to read, and one odd frame cannot throw it far off.
    private static final double FPS_INTERVAL = 0.5;

    private int    fpsFrames  = 0;
    private double fpsSeconds = 0;

    private static final float TIME_STEP = 1f / 96f;   // 15 minutes per keypress

    public ControlsHud(JobModule engine, SceneManager scenes) {
        this.engine = engine;
        this.scenes = scenes;
    }

    @Override public RenderStage stage() { return RenderStage.UI; }

    // ---- Render (GL thread) ------------------------------------------------

    @Override
    public void draw(RenderFrame frame) {
        if (rmlUi == null) return;

        WorldClock clock = currentClock();

        boolean escDown = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_ESCAPE);
        if (escDown && !escWasDown) {
            clock.setPaused(!clock.isPaused());
        }
        escWasDown = escDown;

        profilerKeys(clock);

        // Not only on a key: a world swapped in while paused brings a clock that is running.
        boolean paused = clock.isPaused();
        if (!paused && profiler.isHeld()) profiler.close();
        Scene   scene = scenes.drawn().scene();
        boolean dives = Worlds.isLand(scene.name()) && scene.view().isLed();    // which has the screen to itself
        show(new Shown(paused, paused && !profiler.isHeld(), !paused && !profiler.isOpen() && !dives));

        // ---- Time-of-day controls (- / =) ----------------------------------
        boolean minusDown = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_MINUS);
        boolean equalDown = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_EQUAL);
        if (minusDown && !minusWasDown) {
            clock.setTimeOfDay(Math.max(0f, Math.min(1f, clock.timeOfDay() - TIME_STEP)));
        }
        if (equalDown && !equalWasDown) {
            clock.setTimeOfDay(Math.max(0f, Math.min(1f, clock.timeOfDay() + TIME_STEP)));
        }
        minusWasDown = minusDown;
        equalWasDown = equalDown;

        boolean f6Down = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_F6);
        if (f6Down && !f6WasDown) engine.toggleShadows();
        f6WasDown = f6Down;

        boolean f9Down = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_F9);
        if (f9Down && !f9WasDown) engine.nextSmoothing();
        f9WasDown = f9Down;
        boolean kDown = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_K);
        if (kDown && !kWasDown) Weather.next();
        kWasDown = kDown;

        if (shown.menu()) {
            pauseMenu.forwardMouse(frame.width(), frame.height());
        }
        try (Profiler.Scope s = Profiler.scope("profiler panel")) {
            profiler.update(frame.width(), frame.height());
        }

        // Every frame, so that key presses and a new world show even when paused.
        updateStats(frame, clock);
        updateLoading();

        try (Profiler.Scope s = Profiler.scope("lay out")) {
            rmlUi.update();
        }
        rmlUi.render();
    }

    private void profilerKeys(WorldClock clock) {
        boolean enter = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_ENTER);
        boolean tab   = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_TAB);
        boolean back  = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_BACKSPACE);
        if (enter && !enterWasDown) {
            if (!profiler.isOpen()) {
                profiler.open();
            } else if (!profiler.isHeld()) {
                profiler.hold();
                clock.setPaused(true);
            } else {
                clock.setPaused(false);    // which closes it
            }
        }
        if (profiler.isOpen() && tab && !tabWasDown) profiler.switchSlowest();
        if (profiler.isOpen() && back && !backWasDown) {
            if (profiler.isHeld()) clock.setPaused(false);
            profiler.restart();
        }
        enterWasDown = enter;
        tabWasDown   = tab;
        backWasDown  = back;
    }

    /** Where the camera is, for a text that is copied. */
    private String place() {
        SceneManager.Drawn drawn = scenes.drawn();
        Vec3f              at    = drawn.view().cameraPos();
        return String.format(Locale.ROOT, "%s, seed %x, x %.1f y %.1f z %.1f, window %d x %d", drawn.scene().name(),
                drawn.scene().view().config().seed(), at.x(), at.y(), at.z(),
                engine.window.getW(), engine.window.getH());
    }

    private void updateStats(RenderFrame frame, WorldClock clock) {
        Scene  scene = scenes.drawn().scene();
        String world = scene.name();
        // Until the first world has arrived there is nothing to steer or to report.
        rmlUi.setModelFloat("hud", "ready", world.equals(SceneManager.EMPTY) ? 0f : 1f);
        // Nothing else is made from its seed.
        boolean seeded = Worlds.isLand(world);
        rmlUi.setModelFloat("hud", "seeded", seeded ? 1f : 0f);
        rmlUi.setModelString("hud", "seed", seeded ? Long.toHexString(scene.view().config().seed()) : "");
        String land = scene.landAt(frame.view().cameraPos());
        rmlUi.setModelString("hud", "biome", land == null ? "" : land);
        rmlUi.setModelString("hud", "worldId", world);
        rmlUi.setModelString("hud", "world", WorldKeys.title(world));
        MovementController.Kind moves = scene.view().moves();
        rmlUi.setModelFloat("hud", "orbits", moves == MovementController.Kind.ORBIT ? 1f : 0f);
        rmlUi.setModelFloat("hud", "free", moves == MovementController.Kind.FREE ? 1f : 0f);
        rmlUi.setModelFloat("hud", "walks", moves == MovementController.Kind.WALK ? 1f : 0f);
        rmlUi.setModelFloat("hud", "bird", moves == MovementController.Kind.BIRD ? 1f : 0f);
        rmlUi.setModelString("hud", "moves", moves.title);

        Sequence sequence = scene.view().sequence();
        rmlUi.setModelFloat("hud", "led", sequence != null ? 1f : 0f);
        rmlUi.setModelFloat("hud", "space", world.equals(Worlds.OPENING) ? 1f : 0f);
        rmlUi.setModelString("hud", "moment", sequence == null ? "" : String.format(Locale.ROOT, "%.1f / %.0f s%s",
                sequence.shown(), sequence.length(), sequence.isPlaying() ? "" : ", held"));
        rmlUi.setModelString("hud", "earthAway", !world.equals(Worlds.OPENING) ? ""
                : String.format(Locale.ROOT, "%,.0f km", SpacePath.kilometresLeft(sequence.shown())));

        boolean stoned = world.equals(Worlds.STONES.name());
        rmlUi.setModelFloat("hud", "stoned", stoned ? 1f : 0f);
        rmlUi.setModelString("hud", "stone", stoned ? StoneGalleryFeature.nearest(frame.view().cameraPos()) : "");

        boolean grassy = world.equals(Worlds.GRASSES.name());
        rmlUi.setModelFloat("hud", "grassy", grassy ? 1f : 0f);
        rmlUi.setModelString("hud", "grass", grassy ? GrassGalleryFeature.nearest(frame.view().cameraPos()) : "");

        boolean shrubby = world.equals(Worlds.ACCENTS.name());
        rmlUi.setModelFloat("hud", "shrubby", shrubby ? 1f : 0f);
        rmlUi.setModelString("hud", "shrub", shrubby ? AccentGalleryFeature.nearest(frame.view().cameraPos()) : "");
        rmlUi.setModelString("hud", "bed", shrubby ? AccentGalleryFeature.place(frame.view().cameraPos()) : "");

        boolean forest = world.equals(Worlds.FOREST.name());
        boolean treed  = forest || world.equals(Worlds.TREES.name());
        rmlUi.setModelFloat("hud", "treed", treed ? 1f : 0f);
        rmlUi.setModelString("hud", "tree", !treed ? ""
                : forest ? ForestFeature.nearest(frame.view().cameraPos()) : TreeGalleryFeature.nearest(frame.view().cameraPos()));
        rmlUi.setModelString("hud", "treeDetail", Versions.title());

        rmlUi.setModelString("hud", "weather", Weather.chosen().title);
        rmlUi.setModelString("hud", "smoothing", engine.smoothing().title());
        rmlUi.setModelString("hud", "collisions", Colliders.title());

        // Time display
        rmlUi.setModelString("hud", "timeOfDay", formatTime(clock.timeOfDay()));

        fpsFrames++;
        fpsSeconds += frame.seconds();
        if (fpsSeconds >= FPS_INTERVAL) {
            rmlUi.setModelString("hud", "fps", String.valueOf(Math.round(fpsFrames / fpsSeconds)));
            fpsFrames  = 0;
            fpsSeconds = 0;
        }

        Runtime rt  = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long maxMb  = rt.maxMemory() / (1024 * 1024);
        rmlUi.setModelString("hud", "mem", usedMb + " / " + maxMb + " MB");

        // Strings, because a bound float is printed with all its decimals.
        rmlUi.setModelString("hud", "fov",  String.format(Locale.ROOT, "%.0f\u00b0", frame.view().fov()));
        rmlUi.setModelString("hud", "speed", formatSpeed(scene.view().speed()));
        rmlUi.setModelString("hud", "posX", formatPosition(frame.view().cameraPos().x()));
        rmlUi.setModelString("hud", "posY", formatPosition(frame.view().cameraPos().y()));
        rmlUi.setModelString("hud", "posZ", formatPosition(frame.view().cameraPos().z()));
        rmlUi.setModelString("hud", "heading", formatHeading(frame.view().heading()));
        rmlUi.setModelString("hud", "pitch", formatPitch(frame.view().pitch()));
    }

    private void updateLoading() {
        SceneManager.Loading loading = scenes.loading();
        rmlUi.setModelFloat("loading", "active", loading == null ? 0f : 1f);
        if (loading == null) return;
        boolean first = scenes.drawn().scene().name().equals(SceneManager.EMPTY);
        boolean made  = first || Worlds.isLand(loading.name());
        rmlUi.setModelFloat("loading", "first", first ? 1f : 0f);
        rmlUi.setModelString("loading", "label", loading.sequence() ? "Getting the dive ready" : made ? "Making world" : "Loading " + WorldKeys.title(loading.name()));
        rmlUi.setModelString("loading", "percent", (int) (loading.progress() * 100f) + "%");
    }

    private void show(Shown wanted) {
        if (wanted.cursor() != shown.cursor()) {
            engine.inputHandler.setCursorMode(wanted.cursor() ? GLFW.GLFW_CURSOR_NORMAL : GLFW.GLFW_CURSOR_DISABLED);
        }
        if (wanted.menu() != shown.menu()) {
            if (wanted.menu()) pauseMenu.show(); else pauseMenu.hide();
        }
        if (wanted.live() != shown.live() && liveDoc != 0) {
            if (wanted.live()) rmlUi.showDocument(liveDoc); else rmlUi.hideDocument(liveDoc);
        }
        shown = wanted;
    }

    private void resumeFromPause() {
        currentClock().setPaused(false);
        escWasDown = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_ESCAPE);
    }

    // ---- Helpers -----------------------------------------------------------

    /** The clock of the world on screen. Not to be kept: it changes when the world does. */
    private WorldClock currentClock() {
        return scenes.drawn().scene().view().clock();
    }

    /** Convert a 0–1 time-of-day fraction to a 12-hour clock string, e.g. "6:30 AM". */
    private static String formatTime(float tod) {
        float hours = ((tod % 1f) + 1f) % 1f * 24f;
        int h = (int) hours;
        int m = (int) ((hours - h) * 60);
        String ampm = (h < 12) ? "AM" : "PM";
        int h12 = h % 12;
        if (h12 == 0) h12 = 12;
        return String.format(Locale.ROOT, "%d:%02d %s", h12, m, ampm);
    }

    private static final String[] WINDS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    /** Degrees clockwise from north, and the nearest of the eight winds. */
    private static String formatHeading(double radians) {
        int degrees = Math.floorMod(Math.round(Math.toDegrees(radians)), 360);
        return String.format(Locale.ROOT, "%d\u00b0 %s", degrees, WINDS[Math.round(degrees / 45f) % WINDS.length]);
    }

    private static String formatPitch(double radians) {
        long degrees = Math.round(Math.toDegrees(radians));
        return degrees == 0 ? "0\u00b0 level" : String.format(Locale.ROOT, "%d\u00b0 %s", Math.abs(degrees), degrees > 0 ? "up" : "down");
    }

    private static String formatSpeed(float speed) {
        return String.format(Locale.ROOT, speed < 9.95f ? "%.1f m/s" : "%.0f m/s", speed);
    }

    private static String formatPosition(float coordinate) {
        return String.format(Locale.ROOT, "%.1f", coordinate);
    }

    // ---- GL init -----------------------------------------------------------

    /** RmlUi lasts as long as the engine, so nothing goes into {@code gpu}. */
    @Override
    public void init(GpuScope gpu) {
        try {
            rmlUi = new RmlUi(engine.window.getW(), engine.window.getH());
        } catch (UnsatisfiedLinkError e) {
            System.err.println("[ControlsHud] librmlui_java not found — " +
                               "build native/build.sh and add natives/ to java.library.path");
            rmlUi = null;
            return;
        }

        boolean fontOk = rmlUi.loadFont("res/ui/fonts/Roboto-Regular.ttf");
        if (!fontOk) {
            System.err.println("[ControlsHud] Font not found: res/ui/fonts/Roboto-Regular.ttf");
            System.err.println("  → Download Roboto from fonts.google.com, place in res/ui/fonts/");
        }

        rmlUi.createDataModel("hud",
            new String[]{"orbits", "ready", "seeded", "stoned", "treed", "grassy", "shrubby", "free", "walks", "bird", "led", "space"},
            new String[]{"worldId", "world", "seed", "biome", "stone", "tree", "treeDetail", "grass", "shrub", "bed", "smoothing", "weather", "timeOfDay", "fps", "mem", "fov", "speed", "posX", "posY", "posZ", "heading", "pitch", "collisions", "moves", "moment", "earthAway"});
        rmlUi.createDataModel("loading",
            new String[]{"active", "first"},
            new String[]{"label", "percent"});

        // A style binding is read even while its panel is hidden, and an empty width is not valid.
        rmlUi.setModelString("loading", "percent", "0%");

        liveDoc = rmlUi.loadDocument("res/ui/controls.rml");
        pauseMenu   = new PauseMenu(engine, scenes, rmlUi, this::resumeFromPause);
        profiler    = new ProfilerPanel(engine, rmlUi, this::place);
        long loadingDoc = rmlUi.loadDocument("res/ui/loading.rml");

        if (liveDoc != 0) rmlUi.showDocument(liveDoc);
        // Always shown; its data model hides the panel while nothing is loading.
        if (loadingDoc != 0) rmlUi.showDocument(loadingDoc);

        engine.setFramebufferResizeHandler((w, h) -> {
            if (rmlUi != null) {
                rmlUi.setDimensions(w, h);
            }
        });
    }
}

