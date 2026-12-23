package Ross.Modules.view;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Quaternion;

/**
 * The camera and clock of one world, and the frame drawn from them.
 *
 * <p>The update thread calls {@link #advance} at the start of each tick and {@link #publish} at its end; the only
 * other {@code publish} allowed is one made before that thread starts. The render thread reads {@link #latest()}.
 * {@link #latest()}, {@link #clock()} and {@link #config()} may be used from any thread.
 */
public final class WorldView {

    /** Longest step one tick moves, so that a stall does not make the camera jump. */
    private static final double MAX_STEP_SECONDS = 0.1;

    private final SceneConfig        config;
    private final MovementController controller;
    private final WorldClock         clock;

    /** Owned by the update thread. */
    private Camera camera;

    private volatile FrameSnapshot latest;

    public WorldView(SceneConfig config, UserSettings settings, MovementController controller) {
        this.config     = config;
        this.controller = controller;
        this.clock      = new WorldClock(config.timeOfDay());
        this.camera     = new Camera(config.startPosition(), new Quaternion(), settings.fov());
    }

    /** Moves the camera by one tick, unless the clock is paused. */
    public Tick advance(InputState input, double seconds) {
        // Read once, so a pause arriving now cannot leave the tick half paused.
        if (clock.isPaused()) {
            return new Tick(0, input.withoutMotion(), camera);
        }
        double step = Math.max(0, Math.min(MAX_STEP_SECONDS, seconds));
        camera = controller.move(camera, input, step);
        return new Tick(step, input, camera);
    }

    /** @param aspect window width / height */
    public void publish(float aspect) {
        latest = FrameSnapshot.of(camera, clock.timeOfDay(), config, aspect);
    }

    /** The last published frame, or null before the first {@link #publish}. */
    public FrameSnapshot latest() { return latest; }

    public WorldClock clock() { return clock; }

    public SceneConfig config() { return config; }
}
