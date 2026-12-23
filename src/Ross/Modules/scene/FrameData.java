package Ross.Modules.scene;

import Ross.Modules.JobModule;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.math.Vec4f;

/**
 * Everything about one rendered frame that more than one layer needs.  It is
 * captured once, so every layer draws the same moment even while the update
 * thread moves the camera or the clock.
 *
 * <p>Shaders see the same values through the uniform block in
 * {@code res/shaders/common/frame.glsl}.
 *
 * @param view         rotation only: positions are relative to the camera
 * @param cameraPos    true world position of the camera
 * @param timeOfDay    0 = midnight, 0.25 = dawn, 0.5 = noon, 0.75 = dusk
 * @param sunDir       world-space direction toward the sun
 * @param sunIntensity 0 when the sun is below the horizon or behind the camera, 1 at zenith
 * @param sunColor     warm orange at dawn and dusk, pale yellow-white at noon
 * @param sunScreenX   sun UV in [0,1] when on screen; -1 when behind the camera
 * @param sunScreenY   as {@code sunScreenX}
 * @param aspect       window width / height
 */
public record FrameData(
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
        float aspect) {

    static FrameData capture(JobModule jobs, GameState state, SceneConfig config) {
        // Each volatile is read once: the update thread may replace it at any time.
        Mat4f view       = jobs.modelview;
        Mat4f projection = jobs.perspective;
        Vec3f position   = jobs.position;
        float tod        = state.timeOfDay;

        float angle  = (float) ((tod - 0.5f) * 2.0 * Math.PI);
        Vec3f sunDir = new Vec3f((float) Math.sin(angle), (float) Math.cos(angle), 0.3f).normalize();

        float dayF     = Math.max(0f, smoothstep(0.30f, 0.48f, tod) - smoothstep(0.52f, 0.70f, tod));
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
            sunIntensity   = Math.max(0f, sunDir.y);
        }

        float aspect = (float) jobs.getWindow().getW() / jobs.getWindow().getH();

        // JobModule.position is the negated camera position.
        Vec3f cameraPos = new Vec3f(-position.x(), -position.y(), -position.z());

        return new FrameData(view, projection, cameraPos, tod, sunDir, sunIntensity, sunColor,
                config.hazeStart(), sunScreenX, sunScreenY, config.hazeDensity(), aspect);
    }

    /** GLSL-compatible smoothstep. */
    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3f - 2f * t);
    }
}
