package Ross.Modules;

import Ross.Modules.config.EngineConfig;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputHandler;
import Ross.Modules.input.InputState;
import Ross.Modules.scene.LayerManager;
import Ross.Modules.view.Tick;
import Ross.Modules.view.WorldView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BiConsumer;

public class JobModule {

    public Window window;
    public Engine engine;
    public InputHandler inputHandler;
    public final EngineConfig config;
    public final UserSettings settings;
    /** Runs every job of the engine except those returned by render(). */
    public final JobScheduler scheduler;

    LayerManager layerManager = null;

    /** Optional: e.g. RmlUi {@code setDimensions} when the framebuffer size changes (GL thread). */
    private BiConsumer<Integer, Integer> framebufferResizeHandler;

    public void setFramebufferResizeHandler(BiConsumer<Integer, Integer> handler) {
        this.framebufferResizeHandler = handler;
    }

    /**
     * Called from the GLFW framebuffer-size callback (typically during {@code glfwPollEvents}
     * on the render thread). Updates {@link LayerManager} offscreen targets and notifies UI.
     */
    public void onFramebufferResized(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        if (layerManager != null) {
            layerManager.resize(width, height);
        }
        if (framebufferResizeHandler != null) {
            framebufferResizeHandler.accept(width, height);
        }
    }

    /**
     * Ready jobs returned by render(). They bypass the scheduler's GL lane
     * because all of them must run in the frame that returned them, on the GL
     * thread whatever their flags say, while that lane is budgeted and shared
     * with uploads.
     */
    private final ConcurrentLinkedQueue<Job> renderReady = new ConcurrentLinkedQueue<>();
    private final JobDispatcher renderDispatcher = renderReady::add;

    public Renderer renderer;

    public JobModule(EngineConfig config, UserSettings settings) {
        this.config = config;
        this.settings = settings;
        window = new Window(this, settings);
        engine = new Engine(this);
        inputHandler = new InputHandler();
        scheduler = new JobScheduler(config.workers(), config.maxStreamingJobs());
    }

    /**
     * Start the engine using the v4 Layer system.
     *
     * Push your initial layers via {@link Ross.Modules.scene.Scenes} before calling this:
     * <pre>{@code
     * SceneConfig  scene = SceneConfig.OVERWORLD;
     * WorldView    view  = new WorldView(scene, settings,
     *                                    new FreeFly(scene.flySpeed(), settings.mouseSensitivity()));
     * LayerManager lm    = new LayerManager(view);
     * Scenes.loadMainMenu(lm, taskmaster);
     * taskmaster.start(lm);
     * }</pre>
     */
    public void start(LayerManager lm) {
        this.layerManager = lm;

        window.create(0);
        inputHandler.registerInputHandler(window.getWindowId());
        inputHandler.setCursorPos(0, 0);
        renderer = new Renderer(settings.wireframe());

        // Run all CPU-only onPush() jobs (file I/O, data parsing) and wait for
        // them to finish before entering the render loop.  These jobs were
        // returned by lm.push() calls in Main and collected by LayerManager.
        // GL uploads happen lazily in each layer's first render() call instead.
        scheduler.runAndWaitOnGlThread(lm.drainPushJobs());

        // The first frame may be drawn before the first tick has finished.
        lm.getWorldView().publish(aspect());

        Thread updateThread = new Thread(engine.updateLoop(this));
        updateThread.setName("updateThread");
        updateThread.setDaemon(true);

        engine.run = true;
        updateThread.start();

        window.setVisible(true);

        engine.renderLoop(this);
    }



    // ---- Frame phases ------------------------------------------------------

    /** One update tick. Returns when the tick's foreground jobs have finished. */
    public void updateJobs(double deltaTime) {
        WorldView  view  = layerManager.getWorldView();
        InputState input = inputHandler.take();
        Tick       tick  = view.advance(input, deltaTime);
        scheduler.runAndWait(layerManager.collectUpdateJobs(this, tick));
        // After the jobs, so a frame never sees a tick that is still being worked on.
        view.publish(aspect());
    }

    public void renderJobs(double deltaTime) {
        JobProfiler.markFrame("FRAME START", System.nanoTime(), "Frame");

        // Bounded so a burst of pending uploads cannot stall the whole frame.
        scheduler.drainGl(config.glUploadBudgetMs());

        for (Job job : layerManager.renderFrame(this, deltaTime))
            submitForThisFrame(job);
        runRenderJobs();
        JobProfiler.markFrame("FRAME END", System.nanoTime(), "Frame");

    }

    private float aspect() {
        return (float) window.getW() / window.getH();
    }

    private void submitForThisFrame(Job job) {
        job.initTime = System.nanoTime();
        job.submitTo(renderDispatcher);
    }

    /**
     * Runs the ready render jobs here, in {@link Job#compareTo} order, until
     * none are left, so subtasks and dependents among them finish this frame.
     */
    private void runRenderJobs() {
        List<Job> batch = new ArrayList<>();
        while (true) {
            Job job;
            while ((job = renderReady.poll()) != null) {
                batch.add(job);
            }
            if (batch.isEmpty()) return;

            Collections.sort(batch);
            for (Job ready : batch) {
                ready.execute();
            }
            batch.clear();
        }
    }



    public Window getWindow() {
        return window;
    }

    public void setWindow(Window window) {
        this.window = window;
    }

    public Engine getEngine() {
        return engine;
    }

    public void setEngine(Engine engine) {
        this.engine = engine;
    }



}
