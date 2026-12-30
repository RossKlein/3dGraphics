package Ross.Modules.view;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.weather.Air;
import Ross.Modules.math.Vec4f;

/**
 * Everything about one rendered frame that more than one feature needs.  It is
 * captured once per update tick, so every feature draws the same moment even
 * while the update thread moves the camera or the clock.
 *
 * <p>Shaders see the same values through the uniform block {@code FrameData} in
 * {@code res/shaders/common/frame.glsl}.
 *
 * @param view         rotation only: positions are relative to the camera
 * @param cameraPos    true world position of the camera
 * @param timeOfDay    0 = midnight, 0.25 = dawn, 0.5 = noon, 0.75 = dusk
 * @param sunDir       world-space direction toward the sun
 * @param sunIntensity 0 when the sun is below the horizon or behind the camera, 1 at its highest
 * @param sunColor     warm orange at dawn and dusk, pale yellow-white at noon
 * @param hazeStart    metres from the camera at which haze begins, see {@link Haze}
 * @param sunScreenX   sun UV in [0,1] when on screen; -1 when behind the camera
 * @param sunScreenY   as {@code sunScreenX}
 * @param hazeDensity  how quickly it thickens beyond that
 * @param hazeBend     1 if it does so evenly, more if hardly at first and then ever faster
 * @param aspect       window width / height
 * @param fov          vertical field of view in degrees
 * @param air          clouds and wind
 */
public record FrameSnapshot(
        Mat4f view,
        Mat4f projection,
        Vec3f cameraPos,
        float timeOfDay,
        Vec3f sunDir,
        float sunIntensity,
        Vec3f sunColor,
        float hazeStart,
        float sunScreenX,
        float sunScreenY,
        float hazeDensity,
        float hazeBend,
        float aspect,
        float fov,
        Air   air) {

    /**
     * How far the sun's way across the sky leans from upright, as its offset towards +z for each unit of the circle it
     * runs. It keeps the sun from ever standing overhead, where walls and level ground would be all that it told apart.
     */
    private static final float SUN_LEAN = 0.85f;

    static FrameSnapshot of(Camera camera, float timeOfDay, SceneConfig config, float aspect, Air air) {
        Mat4f view       = camera.rotation().toMatrix();
        Mat4f projection = new Mat4f().infinitePerspective(camera.fov(), aspect, config.nearPlane());

        float angle  = (float) ((timeOfDay - 0.5f) * 2.0 * Math.PI);
        Vec3f sunDir = new Vec3f((float) Math.sin(angle), (float) Math.cos(angle), SUN_LEAN).normalize();

        // By its height, so that it is warm for the last two hours only: 1 at noon, 0 as it rises and sets.
        float dayF     = smoothstep(0f, 0.5f, (float) Math.cos(angle));
        Vec3f sunColor = new Vec3f(1.0f, 0.50f + dayF * (0.97f - 0.50f), 0.15f + dayF * (0.80f - 0.15f));

        // w=0 so the multiply ignores translation and acts as a 3x3 rotation.
        Vec4f viewDir = view.matrixVecMult(view, new Vec4f(sunDir.x, sunDir.y, sunDir.z, 0f));

        float sunScreenX   = -1f;
        float sunScreenY   = -1f;
        float sunIntensity = 0f;
        if (viewDir.z < -0.001f) {   // in front of the camera
            float invNegVz = 1.0f / (-viewDir.z);
            sunScreenX     = projection.m00() * viewDir.x * invNegVz * 0.5f + 0.5f;
            sunScreenY     = projection.m11() * viewDir.y * invNegVz * 0.5f + 0.5f;
            // Against the height at noon, which the lean keeps short of overhead.
            sunIntensity   = Math.max(0f, sunDir.y) * (float) Math.sqrt(1 + SUN_LEAN * SUN_LEAN);
        }

        Haze haze = Haze.from(camera.position().y, config);
        return new FrameSnapshot(view, projection, camera.position(), timeOfDay, sunDir, sunIntensity, sunColor,
                haze.start(), sunScreenX, sunScreenY, haze.density(), haze.bend(), aspect, camera.fov(), air);
    }

    /** GLSL-compatible smoothstep. */
    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3f - 2f * t);
    }
}
