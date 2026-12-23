package Ross.Instance.overlay;

import Ross.Modules.JobModule;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.scene.SceneManager;
import Ross.Modules.ui.RmlEventListener;
import Ross.Modules.ui.RmlUi;
import Ross.Modules.view.WorldClock;

import org.lwjgl.glfw.GLFW;

/**
 * UI overlay — RmlUi controls reference and live camera stats.
 * When paused (Esc), swaps to {@code res/ui/pause.rml} with a resume control,
 * shows the normal cursor, and forwards mouse input to RmlUi.
 *
 * Time-of-day controls (work in both play and pause):
 *   -   decrease by one hour
 *   =   increase by one hour
 */
public class ControlsHud implements RenderFeature {

    private final JobModule    engine;
    private final SceneManager scenes;

    private RmlUi   rmlUi       = null;
    private long    controlsDoc = 0;
    private long    pauseDoc    = 0;
    /** Whether the pause menu and cursor are up, which lags a clock changed by someone else. */
    private boolean shownPaused  = false;
    private boolean escWasDown   = false;
    private boolean minusWasDown = false;
    private boolean equalWasDown = false;

    // Rolling average FPS — exponential moving average, α = 0.05
    private float avgFps = 0f;
    private final boolean[] prevMouseButtons = new boolean[8];

    private static final float TIME_STEP = 1f / 96f;   // 15 minutes per keypress

    public ControlsHud(JobModule engine, SceneManager scenes) {
        this.engine = engine;
        this.scenes = scenes;
    }

    private final RmlEventListener uiEvents = (elementId, eventType, value) -> {
        if ("resume-btn".equals(elementId) && "click".equals(eventType)) {
            resumeFromPause();
        }
    };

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

        if (clock.isPaused()) {
            forwardUiMouse(frame);
        }

        // Time display — update every frame so it reflects key presses even when paused.
        rmlUi.setModelString("camera", "timeOfDay", formatTime(clock.timeOfDay()));

        if (frame.seconds() > 0.0) {
            float instantFps = (float) (1.0 / frame.seconds());
            avgFps = (avgFps == 0f) ? instantFps : avgFps * 0.95f + instantFps * 0.05f;
        }
        rmlUi.setModelString("camera", "fps", String.valueOf((int) avgFps));

        Runtime rt  = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long maxMb  = rt.maxMemory() / (1024 * 1024);
        rmlUi.setModelString("camera", "mem", usedMb + " / " + maxMb + " MB");

        if (!clock.isPaused()) {
            rmlUi.setModelFloat("camera", "fov",  frame.view().fov());
            rmlUi.setModelFloat("camera", "posX", frame.view().cameraPos().x());
            rmlUi.setModelFloat("camera", "posY", frame.view().cameraPos().y());
            rmlUi.setModelFloat("camera", "posZ", frame.view().cameraPos().z());
        }

        rmlUi.update();
        rmlUi.render();
    }

    private void forwardUiMouse(RenderFrame frame) {
        int w = frame.width();
        int h = frame.height();
        int mx = (int) engine.inputHandler.getXcursor();
        int my = (int) engine.inputHandler.getYcursor();
        mx = Math.max(0, Math.min(mx, w - 1));
        my = Math.max(0, Math.min(my, h - 1));
        rmlUi.mouseMove(mx, my, 0);

        for (int b = 0; b < 3; b++) {
            boolean down = engine.inputHandler.isButtonDown(b);
            if (down != prevMouseButtons[b]) {
                if (down) rmlUi.mouseDown(b, 0);
                else      rmlUi.mouseUp(b, 0);
                prevMouseButtons[b] = down;
            }
        }
    }

    private void applyPauseState(boolean paused) {
        if (rmlUi == null) return;
        shownPaused = paused;
        if (paused) {
            engine.inputHandler.setCursorMode(GLFW.GLFW_CURSOR_NORMAL);
            if (controlsDoc != 0) rmlUi.hideDocument(controlsDoc);
            if (pauseDoc != 0) rmlUi.showDocument(pauseDoc);
            syncMouseButtons();
        } else {
            engine.inputHandler.setCursorMode(GLFW.GLFW_CURSOR_DISABLED);
            if (pauseDoc != 0) rmlUi.hideDocument(pauseDoc);
            if (controlsDoc != 0) rmlUi.showDocument(controlsDoc);
            syncMouseButtons();
        }
    }

    private void syncMouseButtons() {
        for (int i = 0; i < prevMouseButtons.length; i++) {
            prevMouseButtons[i] = engine.inputHandler.isButtonDown(i);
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
        return String.format("%d:%02d %s", h12, m, ampm);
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

        rmlUi.createDataModel("camera",
            new String[]{"fov", "posX", "posY", "posZ"},
            new String[]{"timeOfDay", "fps", "mem"});

        rmlUi.setEventCallback(uiEvents);

        controlsDoc = rmlUi.loadDocument("res/ui/controls.rml");
        pauseDoc    = rmlUi.loadDocument("res/ui/pause.rml");

        if (controlsDoc != 0) rmlUi.showDocument(controlsDoc);
        if (pauseDoc != 0) rmlUi.hideDocument(pauseDoc);

        if (pauseDoc != 0) {
            rmlUi.addEventListener(pauseDoc, "resume-btn", "click");
        }

        engine.setFramebufferResizeHandler((w, h) -> {
            if (rmlUi != null) {
                rmlUi.setDimensions(w, h);
            }
        });
    }
}

