package Ross.Modules.view;

import Ross.Modules.config.LiveSettings;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;
import org.lwjgl.glfw.GLFW;

/**
 * Flies freely in any direction. The mouse turns, W/S move forward and back, A/D left and right, Q/E up and down,
 * all relative to where the camera looks, and the wheel zooms. Holding [ slows down and ] speeds up. A speed or field of
 * view chosen in the settings menu takes over from what the brackets and the wheel made of it.
 */
public final class FreeFly implements MovementController {

    private static final float FOV_PER_SCROLL_STEP = 0.5f;
    private static final float MIN_FOV = 20f;
    private static final float MAX_FOV = 110f;

    /** Seconds of holding a bracket that halve or double the speed, and its limits in world units per second. */
    private static final double DOUBLING  = 0.7;
    private static final float  MIN_SPEED = 2f;
    private static final float  MAX_SPEED = 1000f;

    // Directions in camera space.
    private static final Vec3f FORWARD = new Vec3f(0, 0, -1);
    private static final Vec3f LEFT    = new Vec3f(-1, 0, 0);
    private static final Vec3f UP      = new Vec3f(0, 1, 0);

    private final float        usualSpeed;
    private final LiveSettings settings;

    /** The settings that have been taken over. Used by the update thread only. */
    private UserSettings followed;

    /** Written by the update thread only. */
    private volatile float speed;

    /** @param usualSpeed of this world in world units per second, for a player who has not changed the flying speed */
    public FreeFly(float usualSpeed, LiveSettings settings) {
        this.usualSpeed = usualSpeed;
        this.settings   = settings;
        this.followed   = settings.now();
        this.speed      = chosenSpeed(followed);
    }

    @Override
    public Camera move(Camera camera, InputState input, double seconds) {
        UserSettings now = settings.now();
        float fov = camera.fov();
        if (now != followed) {
            if (now.flySpeed() != followed.flySpeed()) speed = chosenSpeed(now);
            if (now.fov() != followed.fov()) fov = now.fov();
            followed = now;
        }

        changeSpeed(input, seconds);
        Quaternion rotation = MouseLook.turn(camera.rotation(), input.mouseX(), input.mouseY(), now.mouseSensitivity());
        Vec3f position = fly(camera.position(), rotation, input, (float) (speed * seconds));
        fov = Math.max(MIN_FOV, Math.min(MAX_FOV, fov - FOV_PER_SCROLL_STEP * input.scroll()));
        return new Camera(position, rotation, fov);
    }

    @Override
    public Camera look(Camera camera, float mouseX, float mouseY) {
        Quaternion rotation = MouseLook.turn(camera.rotation(), mouseX, mouseY, settings.now().mouseSensitivity());
        return new Camera(camera.position(), rotation, camera.fov());
    }

    private float chosenSpeed(UserSettings chosen) {
        return within(usualSpeed * chosen.flySpeed() / UserSettings.DEFAULT.flySpeed());
    }

    private static float within(float speed) {
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, speed));
    }

    @Override public float speed() { return speed; }

    private void changeSpeed(InputState input, double seconds) {
        int change = (input.isKeyDown(GLFW.GLFW_KEY_RIGHT_BRACKET) ? 1 : 0)
                   - (input.isKeyDown(GLFW.GLFW_KEY_LEFT_BRACKET) ? 1 : 0);
        if (change == 0) return;
        speed = within((float) (speed * Math.pow(2, change * seconds / DOUBLING)));
    }

    private static Vec3f fly(Vec3f position, Quaternion rotation, InputState input, float distance) {
        Vec3f forward = rotation.rotate(rotation, FORWARD).mult(distance);
        Vec3f left    = rotation.rotate(rotation, LEFT).mult(distance);
        Vec3f up      = rotation.rotate(rotation, UP).mult(distance);

        if (input.isKeyDown(GLFW.GLFW_KEY_W)) position = position.add(position, forward);
        if (input.isKeyDown(GLFW.GLFW_KEY_S)) position = position.sub(position, forward);
        if (input.isKeyDown(GLFW.GLFW_KEY_A)) position = position.add(position, left);
        if (input.isKeyDown(GLFW.GLFW_KEY_D)) position = position.sub(position, left);
        if (input.isKeyDown(GLFW.GLFW_KEY_Q)) position = position.add(position, up);
        if (input.isKeyDown(GLFW.GLFW_KEY_E)) position = position.sub(position, up);
        return position;
    }
}
