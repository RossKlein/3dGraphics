package Ross.Modules;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.LiveSettings;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;
import Ross.Modules.view.Camera;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.view.FreeFly;
import Ross.Modules.view.MovementController;
import Ross.Modules.view.Orbit;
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
        Check.run("a frame looks where the next tick will", WorldViewTest::looksAhead);
        Check.run("no frame looks around while paused", WorldViewTest::looksWhilePaused);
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

    /** Several frames may be drawn between two ticks: what they show may not add up, and the tick has to end up at the last. */
    private static void looksAhead() {
        LiveSettings settings = LiveSettings.of(UserSettings.DEFAULT);
        Vec3f start = SceneConfig.OVERWORLD.startPosition();
        for (MovementController controller : new MovementController[] {
                new FreeFly(SPEED, settings), new Orbit(new Vec3f(start.x(), start.y(), start.z() - 40), settings)}) {
            String with = " with " + controller.getClass().getSimpleName();
            WorldView view = view(controller);
            Camera before = view.advance(input(false, 300f, -120f), 0.01).camera();
            FrameSnapshot tick = view.snapshot(1.5f);

            FrameSnapshot frame = null;
            for (int moved = 1; moved <= 4; moved++) frame = view.look(tick, 50f * moved, 20f * moved);
            Camera after = view.advance(input(false, 200f, 80f), 0.01).camera();

            unchanged(new Camera(frame.cameraPos(), frame.rotation(), frame.fov()), after, "at the next tick" + with);
            Check.that(Math.abs(before.rotation().y() - after.rotation().y()) > TOLERANCE, "the mouse turned nothing" + with);
            Check.that(view.look(tick, 0f, 0f) == tick, "a still mouse changed the view" + with);
        }
    }

    private static void looksWhilePaused() {
        WorldView view = view();
        view.advance(input(false, 0f, 0f), 0.01);
        FrameSnapshot tick = view.snapshot(1.5f);
        view.clock().setPaused(true);
        Check.that(view.look(tick, 100f, 60f) == tick, "the view turned while paused");
    }

    private static WorldView view() {
        return view(new FreeFly(SPEED, LiveSettings.of(UserSettings.DEFAULT)));
    }

    private static WorldView view(MovementController controller) {
        return new WorldView(SceneConfig.OVERWORLD, UserSettings.DEFAULT, controller);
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
