package Ross.Modules.view;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;
import Ross.Modules.weather.Air;
import Ross.Modules.math.Vec4f;

/**
 * Everything about one rendered frame that more than one feature needs.  It is
 * captured once per update tick, so every feature draws the same moment even
 * while the update thread moves the camera or the clock.  A frame may turn it
 * by newer mouse movement before it draws, see {@link WorldView#look}.
 *
 * <p>Shaders see the same values through the uniform block {@code FrameData} in
 * {@code res/shaders/common/frame.glsl}.
 *
 * @param view         rotation only: positions are relative to the camera
 * @param cameraPos    true world position of the camera
 * @param rotation     of the camera, from camera space to world space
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
 * @param clear        see {@link Camera}
 * @param centre       the place that the world is drawn around, at any height. It is that of the camera, unless that comes down on a place
 *                     from afar: all that it is going to see has to be there from the start
 * @param air          clouds and wind
 */
public record FrameSnapshot(
        Mat4f view,
        Mat4f projection,
        Vec3f cameraPos,
        Quaternion rotation,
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
        float clear,
        Vec3f centre,
        Air   air) {

    /**
     * How far the sun's way across the sky leans from upright, as its offset towards +z for each unit of the circle it
     * runs. It keeps the sun from ever standing overhead, where walls and level ground would be all that it told apart.
     */
    private static final float SUN_LEAN = 0.85f;

    static FrameSnapshot of(Camera camera, Vec3f centre, float timeOfDay, SceneConfig config, float aspect, Air air) {
        Mat4f view       = camera.rotation().toMatrix();
        Haze  haze       = Haze.from(camera.position().y, config);
        return of(view, camera, centre, near(camera, aspect, config), timeOfDay, haze.start(), haze.density(), haze.bend(), aspect, air);
    }

    private static FrameSnapshot of(Mat4f view, Camera camera, Vec3f centre, float near, float timeOfDay, float hazeStart, float hazeDensity, float hazeBend, float aspect, Air air) {
        Mat4f projection = new Mat4f().infinitePerspective(camera.fov(), aspect, near);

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

        return new FrameSnapshot(view, projection, camera.position(), camera.rotation(), timeOfDay, sunDir, sunIntensity, sunColor,
                hazeStart, sunScreenX, sunScreenY, hazeDensity, hazeBend, aspect, camera.fov(), camera.clear(), centre, air);
    }

    /**
     * Metres that have to be clear for the picture to begin later than its world says, which the depth of what is far off gains by. If it is
     * less there may still be leaves and the like, which nobody runs into.
     */
    private static final float OPEN = 50;

    /** Where the picture begins, along the middle of it: not even in its corners beyond what is clear around the camera. */
    private static float near(Camera camera, float aspect, SceneConfig config) {
        float   begins = (float) (camera.clear() / corner(camera.fov(), aspect));
        boolean open   = camera.clear() >= OPEN && camera.clear() < Float.MAX_VALUE;
        return open ? begins : Math.min(config.nearPlane(), begins);
    }

    /** The same moment seen by another camera. */
    FrameSnapshot from(Camera camera, Vec3f centre, SceneConfig config) {
        return of(camera, centre, timeOfDay, config, aspect, air);
    }

    /** The same moment drawn by a camera in the same place that is turned another way and sees no less. */
    FrameSnapshot drawnAs(Quaternion rotation, float fov) {
        float  begins = -projection.m23() / 2;
        double was    = corner(this.fov, aspect), is = corner(fov, aspect);
        Camera camera = new Camera(cameraPos, rotation, fov, clear);
        return of(rotation.toMatrix(), camera, centre, (float) (begins * was / is), timeOfDay, hazeStart, hazeDensity, hazeBend, aspect, air);
    }

    /** How far off a corner of the picture is, for each metre along its middle. */
    private static double corner(double fov, double aspect) {
        double up = Math.tan(Math.toRadians(fov / 2));
        return Math.sqrt(1 + up * up * (1 + aspect * aspect));
    }

    /** Metres from the camera to the place that the world is drawn around: 0 unless it comes down on that from afar, see {@link #centre}. */
    public double left() {
        return Math.hypot(Math.hypot(centre.x() - cameraPos.x(), centre.y() - cameraPos.y()), centre.z() - cameraPos.z());
    }

    /** Which way the camera looks, in radians clockwise from north, which is towards -z. */
    public double heading() {
        // Where the world's north and east come out in the camera's space says it.
        float east  = -view.matrixVecMult(view, new Vec4f(1, 0, 0, 0)).z;
        float south = -view.matrixVecMult(view, new Vec4f(0, 0, 1, 0)).z;
        return Math.atan2(east, -south);
    }

    /** How far up the camera looks, in radians: 0 level, a quarter turn straight up, below 0 down. */
    public double pitch() {
        float up = -view.matrixVecMult(view, new Vec4f(0, 1, 0, 0)).z;
        return Math.asin(Math.max(-1, Math.min(1, up)));
    }

    Camera camera() { return new Camera(cameraPos, rotation, fov, clear); }

    /** GLSL-compatible smoothstep. */
    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3f - 2f * t);
    }
}
