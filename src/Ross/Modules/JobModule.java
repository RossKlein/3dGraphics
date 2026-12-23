package Ross.Modules;

import Ross.Modules.input.InputHandler;
import Ross.Modules.math.*;
import Ross.Modules.models.Model;
import Ross.Modules.models.ModelBuilder;
import Ross.Modules.models.OBJloader;
import Ross.Modules.models.OBJobject;
import Ross.Modules.scene.Scene;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.CallbackI;
import Ross.Modules.scene.LayerManager;
import Ross.Modules.scene.Utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BiConsumer;

public class JobModule {

    public Window window;
    public Engine engine;
    public InputHandler inputHandler;
    public Time time;
    public static int WORKERS = 3, MAX_STREAMING = 2;
    /** Runs every job of the engine except those returned by render(). */
    public final JobScheduler scheduler;
    volatile public Mat4f modelview;
    volatile public Mat4f perspective;
    private Vec3f target;
    private Vec3f zdir;
    private Camera camera;
    private Quaternion rotation;
    private Utils utils;
    Vec3f zero_one_zero;
    Vec3f none_zero_zero;

    //things that are shared across threads and used in jobs
    volatile public Quaternion rotationctrl;
    volatile public float fov;
    volatile public float xrotate;
    volatile public float yrotate;
    volatile public float zrotate;
    volatile public Vec3f position = new Vec3f(0, 0, -30);

    Scene        currentScene  = null;
    LayerManager layerManager = null;

    /** When true, gameplay movement (controls job) and camera mouse look are frozen; UI may use mouse. */
    public volatile boolean paused = false;

    /** Optional: e.g. RmlUi {@code setDimensions} when the framebuffer size changes (GL thread). */
    private BiConsumer<Integer, Integer> framebufferResizeHandler;

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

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

    public JobModule() {
        time = new Time();
        window = new Window(this);
        window.setSize(Settings.width, Settings.height);
        engine = new Engine(this);
        inputHandler = new InputHandler();
        scheduler = new JobScheduler(WORKERS, MAX_STREAMING);
        camera = new Camera();
        camera.rotate(0, 0, 0);
        target = zdir =  new Vec3f(0, 0, -1);
        rotation = new Quaternion();
        rotationctrl = new Quaternion();
        utils = new Utils();
        modelview = perspective = new Mat4f().identity();
        zero_one_zero = new Vec3f(0, 1, 0);
        none_zero_zero = new Vec3f(-1, 0, 0);

    }
    public void start(Scene currentscene) {



        window.create(0);
        inputHandler.registerInputHandler( window.getWindowId());
        inputHandler.setCursorPos(0,0);
        renderer = new Renderer();
        utils.setInputHandler(inputHandler);
        utils.fov = 70;

        this.currentScene = currentscene;
        Thread updateThread = new Thread(engine.updateLoop(this));
        updateThread.setName("updateThread");
        updateThread.setDaemon(true);

        engine.run = true;
        updateThread.start();

        window.setVisible(true);


        //test

        scheduler.runAndWaitOnGlThread(currentScene.start(this, utils));


        //last thing to do
        engine.renderLoop(this);

    }

    /**
     * Start the engine using the v4 Layer system.
     *
     * Push your initial layers via {@link Ross.Modules.scene.Scenes} before calling this:
     * <pre>{@code
     * LayerManager lm = new LayerManager();
     * GameState    gs = new GameState();
     * Scenes.loadMainMenu(lm, taskmaster);
     * taskmaster.start(lm);
     * }</pre>
     */
    public void start(LayerManager lm) {
        this.layerManager = lm;

        window.create(0);
        inputHandler.registerInputHandler(window.getWindowId());
        inputHandler.setCursorPos(0, 0);
        renderer = new Renderer();
        utils.setInputHandler(inputHandler);
        utils.fov = 70;
        fov = 70;  // default so the camera projection is valid from frame 1

        // Run all CPU-only onPush() jobs (file I/O, data parsing) and wait for
        // them to finish before entering the render loop.  These jobs were
        // returned by lm.push() calls in Main and collected by LayerManager.
        // GL uploads happen lazily in each layer's first render() call instead.
        scheduler.runAndWaitOnGlThread(lm.drainPushJobs());

        Thread updateThread = new Thread(engine.updateLoop(this));
        updateThread.setName("updateThread");
        updateThread.setDaemon(true);

        engine.run = true;
        updateThread.start();

        window.setVisible(true);

        engine.renderLoop(this);
    }



    // ---- Camera ------------------------------------------------------------

    /**
     * Movement and matrices share one job so the matrices are never built from
     * a rotation that is being written.
     */
    private final Job cameraJob = new Job() {
        { name = "camera"; priority = Priority.CRITICAL; }

        @Override
        public void code() {
            if (!paused) {
                applyControls();
            }
            updateMatrices();
        }
    };

    private void applyControls() {
        zrotate /= 2;
        yrotate /= 2;
        xrotate /= 2;

        if(inputHandler.isKeyDown(GLFW.GLFW_KEY_LEFT_CONTROL)) { //ctrl

            rotationctrl = rotationctrl.mult(rotationctrl,rotationctrl.rotation(1, 0, 0, -0.2f * yrotate) );
            rotationctrl = rotationctrl.mult(rotationctrl.rotation(0, 1, 0, -0.2f * xrotate), rotationctrl);


        } else {

            Quaternion y = rotationctrl.rotation(1, 0, 0, -0.4f * yrotate);
            Quaternion x = rotationctrl.rotation(0, 1, 0, -0.4f * xrotate);


            Vec3f yDir = rotation.rotate(rotation, zero_one_zero);
            if(yDir.dot(new Vec3f(0, 1, 0), yDir) < 0){
                x = rotationctrl.rotation(0, -1, 0, -0.4f * xrotate);

            }
            Quaternion z = rotationctrl.rotation(0, 0, 1, -0.4f * zrotate).conjugate();
            rotation = rotation.mult(rotation, z);
            rotation = rotation.mult(rotation, y);
            rotation = rotation.mult(x, rotation);
        }

        Vec3f forward = rotation.rotate(rotation, zdir);
        Vec3f xDir = rotation.rotate(rotation, none_zero_zero);
        Vec3f yDir = rotation.rotate(rotation, zero_one_zero);
        float scale = 0.5f;
        forward = forward.mult(scale);
        xDir = xDir.mult(scale);
        yDir = yDir.mult(scale);


        if (inputHandler.isKeyDown(87)) { //w

            position = position.sub(position, forward);
        }
        if (inputHandler.isKeyDown(83)) {//s
            position = position.add(position, forward);

        }
        if (inputHandler.isKeyDown(65)) {//a
            position = position.sub(position, xDir);
        }
        if (inputHandler.isKeyDown(68)) {//d
            position = position.add(position, xDir);

        }
        if (inputHandler.isKeyDown(81)) {//q
            position = position.sub(position, yDir);
        }
        if (inputHandler.isKeyDown(69)) {//e
            position = position.add(position, yDir);

        }
    }

    private void updateMatrices() {
        perspective = perspective.projection(fov, (float) Settings.width/(float)Settings.height, 0.01f, -1000);

        modelview = rotation.toMatrix();
    }

    // ---- Frame phases ------------------------------------------------------

    /** One update tick. Returns when the tick's foreground jobs have finished. */
    public void updateJobs(double deltaTime) {
        List<Job> jobs = new ArrayList<>();
        jobs.add(cameraJob);

        if (layerManager != null) {
            jobs.addAll(layerManager.collectUpdateJobs(this));
        } else if (currentScene != null) {
            jobs.addAll(currentScene.update(this));
        }

        scheduler.runAndWait(jobs);
    }

    /**
     * Maximum milliseconds to spend draining GL-upload jobs per frame.
     * Keeps frame hitches bounded even when many chunks finish simultaneously.
     * At 100 FPS the total frame budget is 10 ms; we reserve 2 ms for uploads
     * so the scene still renders at full rate during heavy loading.
     */
    public static final double GL_UPLOAD_BUDGET_MS = 2.0;

    public void renderJobs(double deltaTime) {
        JobProfiler.markFrame("FRAME START", System.nanoTime(), "Frame");

        // Bounded so a burst of pending uploads cannot stall the whole frame.
        scheduler.drainGl(GL_UPLOAD_BUDGET_MS);

        utils.setGameInputEnabled(!paused);
        utils.updateInput();

        if (layerManager != null) {
            for (Job job : layerManager.renderFrame(this, deltaTime))
                submitForThisFrame(job);
        } else if (currentScene != null) {
            for (Job job : currentScene.render(this, deltaTime))
                submitForThisFrame(job);
        }
        runRenderJobs();
        JobProfiler.markFrame("FRAME END", System.nanoTime(), "Frame");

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



    public Utils getUtils() {
        return utils;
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
