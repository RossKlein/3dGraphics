package Ross.Modules;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.LiveSettings;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;
import Ross.Modules.view.Camera;
import Ross.Modules.view.FreeFly;
import Ross.Modules.view.Tick;
import Ross.Modules.view.WorldView;
import org.lwjgl.glfw.GLFW;

/** Camera movement through {@link WorldView}. */
public final class WorldViewTest {

    private static final float SPEED = 50f;
    private static final float TOLERANCE = 0.01f;

    public static void main(String[] args) {
        Check.run("flying speed does not depend on the tick rate", WorldViewTest::tickRate);
        Check.run("nothing moves while paused", WorldViewTest::paused);
        Check.finish();
    }

    private static void tickRate() {
        Vec3f start = SceneConfig.OVERWORLD.startPosition();
        for (int ticksPerSecond : new int[] {50, 200}) {
            WorldView view = view();
            Camera camera = null;
            for (int i = 0; i < ticksPerSecond; i++) {
                camera = view.advance(input(true, 0f, 0f), 1.0 / ticksPerSecond).camera();
            }
            String at = " at " + ticksPerSecond + " ticks per second";
            near(start.x(), camera.position().x(), "x" + at);
            near(start.y(), camera.position().y(), "y" + at);
            near(start.z() - SPEED, camera.position().z(), "z" + at);
        }
    }

    private static void paused() {
        WorldView view = view();
        Camera before = view.advance(input(false, 0f, 0f), 0.02).camera();

        view.clock().setPaused(true);
        Tick paused = view.advance(input(true, 100f, 60f), 0.02);
        unchanged(before, paused.camera(), "while paused");

        view.clock().setPaused(false);
        Tick resumed = view.advance(input(false, 0f, 0f), 0.02);
        unchanged(before, resumed.camera(), "after resuming");
    }

    private static WorldView view() {
        UserSettings settings = UserSettings.DEFAULT;
        return new WorldView(SceneConfig.OVERWORLD, settings, new FreeFly(SPEED, LiveSettings.of(settings)));
    }

    private static InputState input(boolean forward, float mouseX, float mouseY) {
        boolean[] keys = new boolean[GLFW.GLFW_KEY_LAST + 1];
        keys[GLFW.GLFW_KEY_W] = forward;
        return new InputState(keys, mouseX, mouseY, 0f);
    }

    private static void unchanged(Camera expected, Camera actual, String when) {
        Vec3f p = expected.position();
        near(p.x(), actual.position().x(), "x " + when);
        near(p.y(), actual.position().y(), "y " + when);
        near(p.z(), actual.position().z(), "z " + when);
        Quaternion r = expected.rotation();
        near(r.x(), actual.rotation().x(), "rotation x " + when);
        near(r.y(), actual.rotation().y(), "rotation y " + when);
        near(r.z(), actual.rotation().z(), "rotation z " + when);
        near(r.w(), actual.rotation().w(), "rotation w " + when);
    }

    private static void near(float expected, float actual, String message) {
        Check.that(Math.abs(expected - actual) <= TOLERANCE,
                message + ": expected " + expected + " but was " + actual);
    }
}
