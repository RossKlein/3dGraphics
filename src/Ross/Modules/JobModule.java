package Ross.Modules;

import Ross.Modules.config.EngineConfig;
import Ross.Modules.config.LiveSettings;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputHandler;
import Ross.Modules.profile.Profiler;
import Ross.Modules.render.GpuTimer;
import Ross.Modules.render.Renderer;
import Ross.Modules.render.Smoothing;
import Ross.Modules.scene.SceneManager;

import java.util.function.BiConsumer;

public class JobModule {

    public Window window;
    public Engine engine;
    public InputHandler inputHandler;
    public final EngineConfig config;
    public final LiveSettings settings;
    /** Runs every job of the engine. */
    public final JobScheduler scheduler;

    private SceneManager scenes;
    private Renderer     renderer;

    /** Optional: e.g. RmlUi {@code setDimensions} when the framebuffer size changes (GL thread). */
    private BiConsumer<Integer, Integer> framebufferResizeHandler;

    public void setFramebufferResizeHandler(BiConsumer<Integer, Integer> handler) {
        this.framebufferResizeHandler = handler;
    }

    /**
     * Called from the GLFW framebuffer-size callback (typically during {@code glfwPollEvents}
     * on the render thread). Updates the {@link Renderer}'s offscreen targets and notifies UI.
     */
    public void onFramebufferResized(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        if (renderer != null) {
            renderer.resize(width, height);
        }
        if (framebufferResizeHandler != null) {
            framebufferResizeHandler.accept(width, height);
        }
    }

    public JobModule(EngineConfig config, LiveSettings settings) {
        this.config = config;
        this.settings = settings;
        window = new Window(this, settings.now());
        engine = new Engine(this);
        inputHandler = new InputHandler();
        scheduler = new JobScheduler(config.workers(), config.maxStreamingJobs());
    }

    /**
     * Opens the window, loads the world requested from {@code scenes} and runs the loop until the window is closed.
     * Add the overlays and request the first world before calling this:
     * <pre>{@code
     * SceneManager scenes = new SceneManager(jobModule.scheduler, settings);
     * scenes.addOverlay(new WorldKeys(scenes));
     * scenes.request(Worlds.OVERWORLD);
     * jobModule.start(scenes);
     * }</pre>
     */
    public void start(SceneManager scenes) {
        this.scenes = scenes;

        window.create(0);
        inputHandler.registerInputHandler(window.getWindowId());
        inputHandler.setCursorPos(0, 0);
        UserSettings chosen = settings.now();
        renderer = new Renderer(window.getW(), window.getH(), chosen.wireframe(), chosen.shadowResolution(),
                chosen.shadowDistance());
        renderer.setPictureScale(chosen.pictureScale());
        renderer.setToneMapped(chosen.toneMapped());
        renderer.setColourCorrected(chosen.colourCorrected());
        renderer.setAmbientOcclusion(chosen.ambientOcclusion());
        renderer.setLightShafts(chosen.lightShafts());
        renderer.setGlossyLeaves(chosen.glossyLeaves());
        renderer.setBloom(chosen.bloom());

        scenes.setPictureHeight(() -> Math.round(window.getH() * settings.now().pictureScale()));
        // Returns once the world can be drawn, so the first frame has something to show.
        scenes.start(aspect());

        Thread updateThread = new Thread(engine.updateLoop(this));
        updateThread.setName("updateThread");
        updateThread.setDaemon(true);

        engine.run = true;
        updateThread.start();

        window.setVisible(true);

        engine.renderLoop(this);
    }



    /**
     * Saves other settings and applies them at once, but for the wireframe, the shadow map and the window's size, which
     * are read when the program starts. GL thread only.
     */
    public void changeSettings(UserSettings wanted) {
        UserSettings before = settings.now();
        settings.change(wanted);
        if (wanted.vsync() != before.vsync()) window.setvSync(wanted.vsync());
        if (wanted.maximized() != before.maximized()) window.setMaximized(wanted.maximized());
        renderer.setPictureScale(wanted.pictureScale());
        renderer.setToneMapped(wanted.toneMapped());
        renderer.setColourCorrected(wanted.colourCorrected());
        renderer.setAmbientOcclusion(wanted.ambientOcclusion());
        renderer.setLightShafts(wanted.lightShafts());
        renderer.setGlossyLeaves(wanted.glossyLeaves());
        renderer.setBloom(wanted.bloom());
    }

    /** Turns the sun's shadows off, or on again. GL thread only. */
    public void toggleShadows() {
        renderer.toggleShadows();
    }

    /** How the picture is smoothed. GL thread only. */
    public Smoothing.Mode smoothing() {
        return renderer.smoothing();
    }

    /** Goes on to the next way of smoothing the picture. GL thread only. */
    public void nextSmoothing() {
        renderer.nextSmoothing();
    }

    // ---- Frame phases ------------------------------------------------------

    /** One update tick. Returns when the tick's foreground jobs have finished. */
    public void updateJobs(double deltaTime) {
        scenes.update(inputHandler.take(), deltaTime, aspect());
    }

    /** Most frames to draw in a second just now, or 0 for no limit. GL thread. */
    double maxFps() { return scenes.wakesCard() ? 0 : settings.now().maxFps(); }

    public void renderJobs(double deltaTime) {
        GpuTimer timer = renderer.timer();
        try (Profiler.Scope frame = timer.frame()) {
            // Bounded so a burst of pending uploads cannot stall the whole frame.
            try (Profiler.Scope s = timer.scope("uploads")) {
                scheduler.drainGl(config.glUploadBudgetMs());
            }

            // Before drawn() is read, so that a world freed here cannot be the one drawn.
            scenes.freeRetired();
            SceneManager.Rehearsal next = scenes.rehearsal();
            if (next != null) {
                try (Profiler.Scope s = timer.scope("rehearsal")) {
                    renderer.rehearse(next.view(), next.scene().renderers());
                }
                next.done();
            }
            SceneManager.Drawn drawn = scenes.drawn();
            // The mouse is read after drawn(), so it is never behind the tick.
            renderer.draw(drawn.view(inputHandler.mouse()), drawn.scene().renderers(), drawn.scene().postPasses(),
                          drawn.scene().leadsOn(), deltaTime);
        }
    }

    private float aspect() {
        return (float) window.getW() / window.getH();
    }



    public Window getWindow() {
        return window;
    }

    public void setWindow(Window window) {
        this.window = window;
    }

    public void setEngine(Engine engine) {
        this.engine = engine;
    }



}
