package Ross.Modules.view;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Quaternion;
import Ross.Modules.weather.Weather;

/**
 * The camera and clock of one world, and the frames taken from them.
 *
 * <p>The update thread calls {@link #advance} at the start of each tick and {@link #snapshot} at its end; the only
 * other {@code snapshot} allowed is one taken before that thread starts. {@link #look}, {@link #clock()} and {@link #config()} may be
 * used from any thread.
 */
public final class WorldView {

    /** Longest step one tick moves, so that a stall does not make the camera jump. */
    private static final double MAX_STEP_SECONDS = 0.1;

    private final SceneConfig        config;
    private final MovementController controller;
    private final WorldClock         clock;
    /** Owned by the update thread, as is the camera. */
    private final Weather            weather;

    /** Owned by the update thread. */
    private Camera camera;

    public WorldView(SceneConfig config, UserSettings settings, MovementController controller) {
        this.config     = config;
        this.controller = controller;
        this.clock      = new WorldClock(config.timeOfDay());
        this.weather    = new Weather(config.seed());
        this.camera     = new Camera(config.startPosition(), new Quaternion(), settings.fov());
    }

    /** Moves the camera by one tick, unless the clock is paused. */
    public Tick advance(InputState input, double seconds) {
        // Read once, so a pause arriving now cannot leave the tick half paused.
        if (clock.isPaused()) {
            return new Tick(0, input.withoutMotion(), camera);
        }
        double step = Math.max(0, Math.min(MAX_STEP_SECONDS, seconds));
        weather.advance(step);
        camera = controller.move(camera, input, step);
        return new Tick(step, input, camera);
    }

    /** @param aspect window width / height */
    public FrameSnapshot snapshot(float aspect) {
        return FrameSnapshot.of(camera, clock.timeOfDay(), config, aspect, weather.air());
    }

    /**
     * The newest tick's view, turned by mouse movement that is newer still, so that the picture follows the hand at every
     * frame and not at every tick. The camera itself stays as it is and turns at the next tick. Render thread.
     *
     * @param frame  from {@link #snapshot}
     * @param mouseX pixels moved to the right since the tick that the frame is from
     * @param mouseY pixels moved down
     */
    public FrameSnapshot look(FrameSnapshot frame, float mouseX, float mouseY) {
        if ((mouseX == 0 && mouseY == 0) || clock.isPaused()) return frame;
        return frame.from(controller.look(frame.camera(), mouseX, mouseY), config);
    }

    /** World units per second that the camera flies at now, or 0 if it does not fly. From any thread. */
    public float speed() { return controller.speed(); }

    public WorldClock clock() { return clock; }

    public SceneConfig config() { return config; }
}
