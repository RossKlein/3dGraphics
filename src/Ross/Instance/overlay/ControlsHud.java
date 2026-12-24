package Ross.Instance.overlay;

import Ross.Instance.Worlds;
import Ross.Instance.features.rocks.StoneGalleryFeature;
import Ross.Modules.JobModule;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.scene.Scene;
import Ross.Modules.scene.SceneManager;
import Ross.Modules.ui.RmlUi;
import Ross.Modules.view.WorldClock;

import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * UI overlay — RmlUi controls reference, live stats and the loading bar of a world on its way.
 * When paused (Esc), swaps the first two for the {@link PauseMenu},
 * shows the normal cursor, and forwards mouse input to RmlUi.
 *
 * Time-of-day controls (work in both play and pause):
 *   -   decrease by 15 minutes
 *   =   increase by 15 minutes
 *
 * F6 turns the sun's shadows off and on.
 */
public class ControlsHud implements RenderFeature {

    private final JobModule    engine;
    private final SceneManager scenes;

    private RmlUi     rmlUi       = null;
    private long      controlsDoc = 0;
    private PauseMenu pauseMenu   = null;
    /** Whether the pause menu and cursor are up, which lags a clock changed by someone else. */
    private boolean shownPaused  = false;
    private boolean escWasDown   = false;
    private boolean minusWasDown = false;
    private boolean equalWasDown = false;
    private boolean f6WasDown    = false;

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

        // Not only on Esc: a world swapped in while paused brings a clock that is running.
        if (clock.isPaused() != shownPaused) {
            applyPauseState(clock.isPaused());
        }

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

        if (clock.isPaused()) {
            pauseMenu.forwardMouse(frame.width(), frame.height());
        }

        // Every frame, so that key presses and a new world show even when paused.
        updateStats(frame, clock);
        updateLoading();

        rmlUi.update();
        rmlUi.render();
    }

    private void updateStats(RenderFrame frame, WorldClock clock) {
        Scene  scene = scenes.drawn().scene();
        String world = scene.name();
        WorldKeys.Entry entry = WorldKeys.entry(world);
        // Until the first world has arrived there is nothing to steer or to report.
        rmlUi.setModelFloat("hud", "ready", world.equals(SceneManager.EMPTY) ? 0f : 1f);
        // Only the overworld is made from its seed.
        boolean seeded = world.equals(Worlds.OVERWORLD.name());
        rmlUi.setModelFloat("hud", "seeded", seeded ? 1f : 0f);
        rmlUi.setModelString("hud", "seed", seeded ? Long.toHexString(scene.view().config().seed()) : "");
        rmlUi.setModelString("hud", "worldId", world);
        rmlUi.setModelString("hud", "world", WorldKeys.title(world));
        rmlUi.setModelFloat("hud", "orbits", entry != null && entry.orbits() ? 1f : 0f);

        boolean stoned = world.equals(Worlds.STONES.name());
        rmlUi.setModelFloat("hud", "stoned", stoned ? 1f : 0f);
        rmlUi.setModelString("hud", "stone", stoned ? StoneGalleryFeature.nearest(frame.view().cameraPos()) : "");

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
        rmlUi.setModelString("hud", "speed", String.format(Locale.ROOT, "%.0f m/s", scene.view().speed()));
        rmlUi.setModelString("hud", "posX", formatPosition(frame.view().cameraPos().x()));
        rmlUi.setModelString("hud", "posY", formatPosition(frame.view().cameraPos().y()));
        rmlUi.setModelString("hud", "posZ", formatPosition(frame.view().cameraPos().z()));
    }

    private void updateLoading() {
        SceneManager.Loading loading = scenes.loading();
        rmlUi.setModelFloat("loading", "active", loading == null ? 0f : 1f);
        if (loading == null) return;
        boolean first = scenes.drawn().scene().name().equals(SceneManager.EMPTY);
        boolean made  = first || loading.name().equals(Worlds.OVERWORLD.name());
        rmlUi.setModelFloat("loading", "first", first ? 1f : 0f);
        rmlUi.setModelString("loading", "label", made ? "Making world" : "Loading " + WorldKeys.title(loading.name()));
        rmlUi.setModelString("loading", "percent", (int) (loading.progress() * 100f) + "%");
    }

    private void applyPauseState(boolean paused) {
        if (rmlUi == null) return;
        shownPaused = paused;
        if (paused) {
            engine.inputHandler.setCursorMode(GLFW.GLFW_CURSOR_NORMAL);
            if (controlsDoc != 0) rmlUi.hideDocument(controlsDoc);
            pauseMenu.show();
        } else {
            engine.inputHandler.setCursorMode(GLFW.GLFW_CURSOR_DISABLED);
            pauseMenu.hide();
            if (controlsDoc != 0) rmlUi.showDocument(controlsDoc);
        }
    }

    private void resumeFromPause() {
        currentClock().setPaused(false);
        escWasDown = engine.inputHandler.isKeyDown(GLFW.GLFW_KEY_ESCAPE);
        applyPauseState(false);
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

    private static String formatPosition(float coordinate) {
        return String.format(Locale.ROOT, "%.1f", coordinate);
    }

    /** One line of the controls list for each world's key. */
    private static String worldRows() {
        StringBuilder rml = new StringBuilder();
        for (WorldKeys.Entry entry : WorldKeys.WORLDS) {
            rml.append("<div class=\"row\"><span class=\"key\">").append(entry.keyName())
               .append("</span><span class=\"desc\">").append(entry.title()).append("</span></div>\n");
        }
        return rml.toString();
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
            new String[]{"orbits", "ready", "seeded", "stoned"},
            new String[]{"worldId", "world", "seed", "stone", "timeOfDay", "fps", "mem", "fov", "speed", "posX", "posY", "posZ"});
        rmlUi.createDataModel("loading",
            new String[]{"active", "first"},
            new String[]{"label", "percent"});

        // A style binding is read even while its panel is hidden, and an empty width is not valid.
        rmlUi.setModelString("loading", "percent", "0%");

        controlsDoc = rmlUi.loadDocumentFromMemory(
                UiTemplate.fill("res/ui/controls.rml", "<!-- world-rows -->", worldRows()));
        pauseMenu   = new PauseMenu(engine, scenes, rmlUi, this::resumeFromPause);
        long loadingDoc = rmlUi.loadDocument("res/ui/loading.rml");

        if (controlsDoc != 0) rmlUi.showDocument(controlsDoc);
        // Always shown; its data model hides the panel while nothing is loading.
        if (loadingDoc != 0) rmlUi.showDocument(loadingDoc);

        engine.setFramebufferResizeHandler((w, h) -> {
            if (rmlUi != null) {
                rmlUi.setDimensions(w, h);
            }
        });
    }
}

