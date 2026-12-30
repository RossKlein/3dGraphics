package Ross.Modules.view;

import Ross.Modules.config.LiveSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;
import org.lwjgl.glfw.GLFW;

/**
 * Walks on the ground as somebody {@link Obstacles#TALL} metres tall, and falls where there is none. W/S and A/D walk, space jumps, the mouse looks
 * around, and holding [ or ] changes the pace. The view bobs a little with the steps. All is that of a person, {@link #GRAND} times as large.
 */
final class Walk implements MovementController {

    private static final double GRAND = Obstacles.GRAND;

    /** Metres of the eyes above the feet. */
    static final double EYES = 1.73 * GRAND;
    /** Metres around the eyes that are free, less than the body is wide as the bobbing moves them. */
    private static final float CLEAR = (float) (0.35 * GRAND);

    /** Metres per second. */
    private static final float USUAL = (float) (3 * GRAND), SLOWEST = (float) (0.5 * GRAND), FASTEST = (float) (15 * GRAND);
    /** How quickly the wanted pace is reached, by the second, on the ground and in the air. */
    private static final double STARTS = 12, STEERS = 1.5;
    /** Metres per second that one falls at most, and how much faster each second. */
    private static final double FALLS = 55 * GRAND, FALLS_FASTER = Obstacles.GRAVITY * GRAND;
    /** Metres per second that a jump begins with, which takes the feet up by about half of its height. */
    private static final double JUMPS = 4.5 * GRAND;

    /** Metres that the view bobs up and down for each metre per second, and at most however fast one goes; to the sides it is some of that. */
    private static final double BOB = 0.012, MOST_BOB = 0.05 * GRAND, SIDEWAYS = 0.6;
    /** Steps in a second when only just walking, how many more for each metre per second, and at most. */
    private static final double STEPS = 1.3, MORE_STEPS = 0.35 / GRAND, MOST_STEPS = 3.4;
    /** How quickly the bobbing begins and ends, by the second. */
    private static final double BOB_STARTS = 6;

    /** How quickly the eyes follow the feet up a step, by the second, and metres that they are behind at most. */
    private static final double RISES = 15, MOST_BEHIND = 0.3 * GRAND;

    private final LiveSettings settings;
    private final Zoom         zoom;
    private final Pace         pace = new Pace(USUAL, SLOWEST, FASTEST);

    // All from here on is used by the update thread only.
    private final double[] feet = new double[3];
    /** Metres per second that the legs go at, and that one rises. */
    private double  goingX, goingZ, rising;
    private boolean stands;
    /** On the way up from a jump. */
    private boolean jumps;
    /** Metres that the eyes are above where they belong, just after a step up or down. */
    private double  behind;
    /** Metres that the view bobs now, and how far through the steps one is, with half a turn to each. */
    private double  bob, stride;

    Walk(LiveSettings settings, Zoom zoom) {
        this.settings = settings;
        this.zoom     = zoom;
    }

    /** From where the camera is, which becomes the place of the eyes. */
    void begin(Camera camera) {
        feet[0] = camera.position().x();
        feet[1] = camera.position().y() - EYES;
        feet[2] = camera.position().z();
        goingX = goingZ = rising = behind = bob = stride = 0;
        stands = jumps = false;
    }

    boolean stands() { return stands; }

    @Override
    public Camera move(Camera camera, InputState input, double seconds, Obstacles in) {
        pace.change(input, seconds);
        Quaternion rotation = look(camera.rotation(), input.mouseX(), input.mouseY());
        float      fov      = zoom.changed(camera.fov(), input);
        if (seconds <= 0) return new Camera(camera.position(), rotation, fov, CLEAR);

        double heading = Attitude.of(rotation).heading();
        go(input, heading, seconds, in);

        double side = bob * SIDEWAYS * Math.sin(stride);
        Vec3f  eyes = new Vec3f((float) (feet[0] + side * Math.cos(heading)), (float) (feet[1] + EYES + behind - bob * Math.cos(2 * stride)),
                                (float) (feet[2] + side * Math.sin(heading)));
        return new Camera(eyes, rotation, fov, CLEAR);
    }

    private void go(InputState input, double heading, double seconds, Obstacles in) {
        int    ahead = pressed(input, GLFW.GLFW_KEY_W) - pressed(input, GLFW.GLFW_KEY_S), right = pressed(input, GLFW.GLFW_KEY_D) - pressed(input, GLFW.GLFW_KEY_A);
        double much  = ahead == 0 && right == 0 ? 0 : pace.speed() / Math.hypot(ahead, right);
        double wantX = much * (ahead * Math.sin(heading) + right * Math.cos(heading)), wantZ = much * (right * Math.sin(heading) - ahead * Math.cos(heading));
        double soon  = 1 - Math.exp(-(stands ? STARTS : STEERS) * seconds);
        goingX += (wantX - goingX) * soon;
        goingZ += (wantZ - goingZ) * soon;
        rising  = stands ? 0 : Math.max(-FALLS, rising - FALLS_FASTER * seconds);
        if (stands && input.isKeyDown(GLFW.GLFW_KEY_SPACE)) {
            rising = JUMPS;
            jumps  = true;
        }

        double   from     = feet[1];
        boolean  stood    = stands;
        double[] velocity = {goingX, rising, goingZ};
        boolean on = in.walk(feet, velocity, seconds);
        // Something in the way takes speed up or down from it, but never adds any: going over steps and slopes is no jump and no fall, however fast.
        rising = rising > 0 ? Math.max(0, Math.min(rising, velocity[1])) : Math.min(0, Math.max(rising, velocity[1]));
        if (rising <= 0) jumps = false;
        // the ground is still touched when a jump begins
        stands = on && !jumps;

        if (stands && stood) behind += from - feet[1];
        behind = Math.max(-MOST_BEHIND, Math.min(MOST_BEHIND, behind * Math.exp(-RISES * seconds)));

        // by the way that was made, so that nothing bobs before a wall
        double speed = stands ? Math.hypot(velocity[0], velocity[2]) : 0;
        bob    += (Math.min(MOST_BOB, BOB * speed) - bob) * (1 - Math.exp(-BOB_STARTS * seconds));
        stride += Math.PI * Math.min(MOST_STEPS, STEPS + MORE_STEPS * speed) * seconds;
        stride %= 2 * Math.PI;
    }

    private static int pressed(InputState input, int key) { return input.isKeyDown(key) ? 1 : 0; }

    @Override
    public Camera look(Camera camera, float mouseX, float mouseY) {
        return new Camera(camera.position(), look(camera.rotation(), mouseX, mouseY), camera.fov(), camera.clear());
    }

    private Quaternion look(Quaternion rotation, float mouseX, float mouseY) {
        return MouseLook.turnUpright(rotation, mouseX, mouseY, settings.now().mouseSensitivity());
    }

    /** The pace that is chosen, also while standing. */
    @Override public float speed() { return pace.speed(); }

    @Override public Kind kind() { return Kind.WALK; }
}