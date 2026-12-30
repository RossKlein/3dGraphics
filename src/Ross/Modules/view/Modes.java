package Ross.Modules.view;

import Ross.Modules.config.LiveSettings;
import Ross.Modules.input.InputState;
import org.lwjgl.glfw.GLFW;

/** Flying freely, walking, and flying as a bird. F goes on to the next of them, in a world that has ground. */
public final class Modes implements MovementController {

    /**
     * Seconds that whoever has weight moves by at least. After a late tick the next ones follow at once and can be far shorter, and Jolt moves
     * nothing at all in less than a tenth of a millisecond, which would look as if it had run into something and take all its speed.
     */
    private static final double SHORTEST = 0.001;

    private final FreeFly    free;
    private final Walk       walk;
    private final BirdFlight bird;

    /** Written by the update thread only. */
    private volatile MovementController mode;

    private boolean fWasDown;

    /** Seconds of ticks that were too short, which the next one makes up for. */
    private double owed;

    /** @param freeSpeed of this world in metres per second, for a player who has not changed the flying speed */
    public Modes(float freeSpeed, LiveSettings settings) {
        this.free = new FreeFly(freeSpeed, settings);
        this.walk = new Walk(settings, free.zoom());
        this.bird = new BirdFlight(settings, free.zoom());
        this.mode = free;
    }

    @Override
    public Camera move(Camera camera, InputState input, double seconds, Obstacles in) {
        boolean f = input.isKeyDown(GLFW.GLFW_KEY_F);
        if (f && !fWasDown && in.hasGround()) camera = next(camera);
        fWasDown = f;
        if (mode == free) {
            owed = 0;
            return mode.move(camera, input, seconds, in);
        }
        owed += seconds;
        if (owed < SHORTEST) return mode.move(camera, input, 0, in);
        double all = owed;
        owed = 0;
        return mode.move(camera, input, all, in);
    }

    /**
     * To be called before the next {@link #move} by whoever had the camera before and gave it up because F was pressed. That press does
     * not count again, and the player flies freely.
     */
    Camera begin(Camera camera) {
        fWasDown = true;
        mode     = free;
        return new Camera(camera.position(), Attitude.of(camera.rotation()).level().rotation(), camera.fov());
    }

    private Camera next(Camera camera) {
        Camera level = new Camera(camera.position(), Attitude.of(camera.rotation()).level().rotation(), camera.fov());
        if (mode == free) {
            walk.begin(level);
            mode = walk;
        } else if (mode == walk) {
            bird.begin(level, walk.stands());
            mode = bird;
        } else {
            mode = free;
        }
        return level;
    }

    @Override public Camera look(Camera camera, float mouseX, float mouseY) { return mode.look(camera, mouseX, mouseY); }

    @Override public float speed() { return mode.speed(); }

    @Override public Kind kind() { return mode.kind(); }
}