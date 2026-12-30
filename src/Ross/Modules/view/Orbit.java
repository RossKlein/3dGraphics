package Ross.Modules.view;

import Ross.Modules.config.LiveSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;

/**
 * Circles a fixed point, always facing it. The mouse turns around the point and the wheel moves closer or further
 * away.
 */
public final class Orbit implements MovementController {

    private static final float DISTANCE_PER_SCROLL_STEP = 0.9f;
    private static final float MIN_DISTANCE = 5f;
    private static final float MAX_DISTANCE = 200f;

    // Direction in camera space, from what is looked at to the camera.
    private static final Vec3f BACK = new Vec3f(0, 0, 1);

    private final Vec3f        target;
    private final LiveSettings settings;

    /** @param target world position to circle */
    public Orbit(Vec3f target, LiveSettings settings) {
        this.target   = target;
        this.settings = settings;
    }

    @Override
    public Camera move(Camera camera, InputState input, double seconds, Obstacles in) {
        return circle(camera, input.mouseX(), input.mouseY(), input.scroll());
    }

    @Override
    public Camera look(Camera camera, float mouseX, float mouseY) {
        return circle(camera, mouseX, mouseY, 0);
    }

    @Override public boolean glides() { return false; }

    @Override public Kind kind() { return Kind.ORBIT; }

    private Camera circle(Camera camera, float mouseX, float mouseY, float scroll) {
        // Rebuilding the position from the distance would let rounding make an idle camera creep.
        if (mouseX == 0 && mouseY == 0 && scroll == 0) return camera;

        Quaternion rotation = MouseLook.turn(camera.rotation(), mouseX, mouseY, settings.now().mouseSensitivity());

        Vec3f offset = camera.position().sub(camera.position(), target);
        float distance = (float) (Math.sqrt(offset.dot(offset, offset))
                * Math.pow(DISTANCE_PER_SCROLL_STEP, scroll));
        distance = Math.max(MIN_DISTANCE, Math.min(MAX_DISTANCE, distance));

        Vec3f position = target.add(target, rotation.rotate(rotation, BACK).mult(distance));
        return new Camera(position, rotation, camera.fov());
    }
}
