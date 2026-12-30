package Ross.Modules.view;

import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;

/**
 * Where the world is seen from. Treat the parts as read-only: a camera is shared between threads.
 *
 * @param position world position
 * @param rotation from camera space to world space; the camera looks along its own -Z
 * @param fov      vertical field of view in degrees
 */
public record Camera(Vec3f position, Quaternion rotation, float fov) { }
