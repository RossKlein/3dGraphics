package Ross.Modules.view;

import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;

/** Turning with the mouse, for every {@link MovementController} that does it. */
final class MouseLook {

    // Direction in camera space.
    private static final Vec3f UP = new Vec3f(0, 1, 0);

    /** Degrees above and below level that somebody can look who stands upright. */
    private static final double STEEPEST = 88;

    private MouseLook() { }

    /**
     * @param mouseX      pixels moved to the right
     * @param mouseY      pixels moved down
     * @param sensitivity degrees turned per pixel of mouse movement
     * @return {@code rotation} turned by the mouse movement
     */
    static Quaternion turn(Quaternion rotation, float mouseX, float mouseY, float sensitivity) {
        Quaternion pitch = rotation.rotation(1, 0, 0, -sensitivity * mouseY);
        // Upside down, the yaw axis is flipped so the mouse still turns the way it moves on screen.
        float yawAxis = rotation.rotate(rotation, UP).y < 0 ? -1 : 1;
        Quaternion yaw = rotation.rotation(0, yawAxis, 0, -sensitivity * mouseX);

        // Pitch about the camera's own axis, yaw about the world's.
        Quaternion turned = rotation.mult(rotation, pitch);
        // Rounding errors would otherwise build up from tick to tick.
        return rotation.mult(yaw, turned).normalize();
    }

    /** As {@link #turn}, but never past straight up or down. */
    static Quaternion turnUpright(Quaternion rotation, float mouseX, float mouseY, float sensitivity) {
        if (mouseX == 0 && mouseY == 0) return rotation;
        double pitch = Math.toDegrees(Attitude.of(rotation).pitch());
        double up    = Math.max(-STEEPEST - pitch, Math.min(STEEPEST - pitch, -sensitivity * mouseY));
        return turn(rotation, mouseX, (float) (-up / sensitivity), sensitivity);
    }
}
