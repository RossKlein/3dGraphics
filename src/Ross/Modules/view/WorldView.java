package Ross.Modules.view;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;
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

    /** Written by the update thread only. */
    private volatile SceneConfig     config;
    private final MovementController controller;
    private final WorldClock         clock;
    /** Owned by the update thread, as is the camera. */
    private final Weather            weather;

    /** Owned by the update thread. */
    private Camera camera;
    /** Written by the update thread only. */
    private volatile Trail trail;

    private Obstacles obstacles = Obstacles.NONE;

    public WorldView(SceneConfig config, UserSettings settings, MovementController controller) {
        this.config     = config;
        this.controller = controller;
        this.clock      = new WorldClock(config.timeOfDay());
        this.weather    = new Weather(config.seed());
        this.camera     = new Camera(config.startPosition(), new Quaternion(), settings.fov());
        this.trail      = Trail.from(camera.position(), System.nanoTime());
    }

    /** What the camera cannot go through. Only before the first tick. */
    public void keepOutOf(Obstacles obstacles) { this.obstacles = obstacles; }

    /** Moves the camera by one tick, unless the clock is paused. */
    public Tick advance(InputState input, double seconds) {
        // Read once, so a pause arriving now cannot leave the tick half paused.
        if (clock.isPaused()) {
            trail = trail.on(camera.position(), System.nanoTime());
            return still(input);
        }
        double step = Math.max(0, Math.min(MAX_STEP_SECONDS, seconds));
        weather.advance(step);
        if (controller.led() != null) controller.led().breathe(weather.air());
        camera = controller.move(camera, input, step, obstacles);
        trail  = trail.on(camera.position(), System.nanoTime());
        return new Tick(step, input, camera, centre());
    }

    /** A tick in which nothing moves, for a world that is loaded but not shown. */
    public Tick still(InputState input) { return new Tick(0, input.withoutMotion(), camera, centre()); }

    /** The place that the world is drawn around: the camera, unless whatever leads that has another. Update thread. */
    private Vec3f centre() {
        Led led = controller.led();
        return led == null ? camera.position() : led.around(camera);
    }

    /**
     * Has a sequence take the camera with the next tick. Update thread.
     *
     * @param landEnds metres that the land goes on for from now on, as {@link SceneConfig#landEnds} has it
     */
    public void lead(Led led, float landEnds) {
        if (controller.lead(led)) config = config.withLandEnds(landEnds);
    }

    /**
     * What a sequence is going to show that has not begun yet. Update thread.
     *
     * @param seconds  since its beginning
     * @param around   the place that the world is to be drawn around
     * @param landEnds as for {@link #lead}
     */
    public FrameSnapshot preview(Led.Path path, double seconds, Vec3f around, float landEnds, float aspect) {
        return FrameSnapshot.of(path.at(seconds, camera, weather.air()), around, clock.timeOfDay(), config.withLandEnds(landEnds), aspect, weather.air());
    }

    /** @param aspect window width / height */
    public FrameSnapshot snapshot(float aspect) {
        return FrameSnapshot.of(camera, centre(), clock.timeOfDay(), config, aspect, weather.air());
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
        return look(frame, frame.cameraPos(), mouseX, mouseY);
    }

    /**
     * As the other {@code look}, and from where the camera is on its way from tick to tick. There are more or fewer frames than
     * ticks, so that one that showed the newest tick's place would move by none of them, or by one, or by two.
     *
     * @param trail of the tick that the frame is from
     * @param now   {@link System#nanoTime}
     */
    public FrameSnapshot look(FrameSnapshot frame, Trail trail, long now, float mouseX, float mouseY) {
        Led led = controller.led();
        if (led != null) {
            Camera shown = led.show(frame.camera(), frame.air(), now);
            return frame.from(shown, led.around(shown), config);
        }
        return look(frame, controller.glides() ? trail.at(now) : frame.cameraPos(), mouseX, mouseY);
    }

    private FrameSnapshot look(FrameSnapshot frame, Vec3f from, float mouseX, float mouseY) {
        boolean turns = (mouseX != 0 || mouseY != 0) && !clock.isPaused();
        if (!turns && from == frame.cameraPos()) return frame;
        Camera seen = frame.camera();
        seen = new Camera(from, seen.rotation(), seen.fov(), seen.clear());
        return frame.from(turns ? controller.look(seen, mouseX, mouseY) : seen, from, config);
    }

    /** Where the camera has been up to the newest tick. */
    public Trail trail() { return trail; }

    /** World units per second that the camera moves at, or 0 if it has no speed. From any thread. */
    public float speed() { return controller.speed(); }

    /** How the camera is moved now. From any thread. */
    public MovementController.Kind moves() { return controller.kind(); }

    /** What leads the camera, or null if the player does. From any thread. */
    public Sequence sequence() {
        Led led = controller.led();
        return led == null ? null : led.sequence();
    }

    /** Whether a sequence is on its way that has not come to its end yet, held or not. From any thread. */
    public boolean isLed() {
        Sequence sequence = sequence();
        return sequence != null && !sequence.isAtEnd();
    }

    public WorldClock clock() { return clock; }

    public SceneConfig config() { return config; }
}
