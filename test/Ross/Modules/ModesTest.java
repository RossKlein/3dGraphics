package Ross.Modules;

import Ross.Modules.math.Quaternion;
import Ross.Modules.config.LiveSettings;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Vec3f;
import Ross.Modules.view.Camera;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.view.Modes;
import Ross.Modules.view.MovementController.Kind;
import Ross.Modules.view.Obstacles;
import Ross.Modules.view.WorldView;
import org.lwjgl.glfw.GLFW;

/** Walking and flying as a bird, over ground that is level. */
public final class ModesTest {

    private static final double TICK = 0.01;
    private static final float  GROUND = 60;

    /** Level ground and nothing on it. */
    private static class Level implements Obstacles {

        @Override public boolean hasGround() { return true; }

        @Override public Vec3f way(Vec3f from, Vec3f to, double seconds) { return to; }

        @Override public boolean walk(double[] feet, double[] velocity, double seconds) { return goes(feet, velocity, seconds, GROUND); }

        @Override public boolean glide(double[] at, double[] velocity, double seconds) { return goes(at, velocity, seconds, GROUND + BIRD); }

        private static boolean goes(double[] at, double[] velocity, double seconds, double lowest) {
            double from = at[1];
            for (int i = 0; i < 3; i++) at[i] += velocity[i] * seconds;
            // somebody who stood stays there
            boolean stands = at[1] <= lowest + 1e-6;
            if (stands) at[1] = lowest;
            velocity[1] = (at[1] - from) / seconds;
            return stands;
        }
    }

    public static void main(String[] args) {
        Check.run("F goes through the ways to move, but only where there is ground", ModesTest::cycles);
        Check.run("whoever walks falls and stands at their height", ModesTest::falls);
        Check.run("walking goes at its pace, and the view bobs a little and no more when faster", ModesTest::walks);
        Check.run("whoever walks can jump, and lands again", ModesTest::jumps);
        Check.run("the nose of a bird stays where the mouse has pointed it", ModesTest::nose);
        Check.run("a bird takes off by beating its wings", ModesTest::takesOff);
        Check.run("beating the wings takes no speed forward", ModesTest::keepsSpeed);
        Check.run("a bird that glides with its nose up goes on flying", ModesTest::noseUp);
        Check.run("ticks that are far too short are made up for by the next", ModesTest::shortTicks);
        Check.run("a bird glides far, whatever the tick rate", ModesTest::glides);
        Check.run("a banked bird turns to that side", ModesTest::turns);
        Check.run("a bird levels itself after A or D, and ten times as slowly after the mouse", ModesTest::staysBanked);
        Check.run("a dive gives speed, and most of it is still there after it", ModesTest::dives);
        Check.run("the brackets make a bird do all of it faster", ModesTest::pace);
        Check.run("a frame looks where the next tick will", ModesTest::looksAhead);
        Check.finish();
    }

    private static void cycles() {
        WorldView view = view(new Level());
        for (Kind kind : new Kind[] {Kind.FREE, Kind.WALK, Kind.BIRD, Kind.FREE}) {
            Check.that(view.moves() == kind, "expected " + kind + " but it was " + view.moves());
            press(view, GLFW.GLFW_KEY_F);
        }
        WorldView empty = view(Obstacles.NONE);
        press(empty, GLFW.GLFW_KEY_F);
        Check.that(empty.moves() == Kind.FREE, "walks without ground");
    }

    private static void falls() {
        WorldView view = view(new Level());
        float from = press(view, GLFW.GLFW_KEY_F).position().y();
        float after = run(view, 0.25, 0, 0).position().y();
        near(from - 4.905 / 16 * Obstacles.GRAND, after, 0.6, "a quarter of a second of falling");
        near(GROUND + 1.73 * Obstacles.GRAND, run(view, 5, 0, 0).position().y(), 0.001, "the eyes");
    }

    private static void walks() {
        WorldView view = view(new Level());
        press(view, GLFW.GLFW_KEY_F);
        run(view, 6, 0, 0);
        double slow = bob(view);
        run(view, 1.4, 0, 0, GLFW.GLFW_KEY_RIGHT_BRACKET);
        double fast = bob(view);
        near(12 * Obstacles.GRAND, view.speed(), 0.7, "two doublings of the pace");
        Check.that(slow > 0.03 * Obstacles.GRAND && slow < 0.08 * Obstacles.GRAND, "bobs by " + slow + " m at the usual pace");
        Check.that(fast > slow && fast < 0.101 * Obstacles.GRAND, "bobs by " + fast + " m at 12 m/s");
        Camera a = run(view, 1, 0, 0);
        near(GROUND + 1.73 * Obstacles.GRAND, a.position().y(), 0.01, "the eyes, standing again");
    }

    /** Metres between the highest and the lowest that the eyes get on the way, after checking how fast that goes. */
    private static double bob(WorldView view) {
        Camera from = run(view, 1, 0, 0, GLFW.GLFW_KEY_W);
        double low = 1e9, high = -1e9;
        Camera to = from;
        for (int i = 0; i < 200; i++) {
            to   = run(view, TICK, 0, 0, GLFW.GLFW_KEY_W);
            low  = Math.min(low, to.position().y());
            high = Math.max(high, to.position().y());
        }
        near(2 * view.speed(), from.position().z() - to.position().z(), 0.05, "the way in two seconds");
        return high - low;
    }

    private static void jumps() {
        WorldView view = view(new Level());
        press(view, GLFW.GLFW_KEY_F);
        double stood = run(view, 6, 0, 0).position().y(), high = run(view, TICK, 0, 0, GLFW.GLFW_KEY_SPACE).position().y();
        for (int i = 0; i < 100; i++) high = Math.max(high, run(view, TICK, 0, 0).position().y());
        near(1.03 * Obstacles.GRAND, high - stood, 0.05 * Obstacles.GRAND, "the height of a jump");
        near(stood, run(view, 0.5, 0, 0).position().y(), 0.001, "the eyes after it");
    }

    private static void nose() {
        WorldView view = view(new Level());
        press(view, GLFW.GLFW_KEY_F);
        run(view, 6, 0, 0);
        press(view, GLFW.GLFW_KEY_F);
        run(view, 2, 0, 0, GLFW.GLFW_KEY_SPACE);
        near(0, Math.toDegrees(view.snapshot(1.5f).pitch()), 0.5, "the nose while the wings beat");
        // up steeply, until it hangs in the air
        run(view, 0.5, 0, -10);
        double before = Math.toDegrees(view.snapshot(1.5f).pitch()), most = 0, slowest = 99;
        for (int i = 0; i < 300; i++) {
            run(view, TICK, 0, 0);
            double now = Math.toDegrees(view.snapshot(1.5f).pitch());
            most    = Math.max(most, (before - now) / TICK);
            slowest = Math.min(slowest, view.speed());
            before  = now;
        }
        Check.that(most < 1, "the nose falls by " + most + " degrees a second, at " + slowest + " m/s when slowest");
    }

    private static void takesOff() {
        WorldView view = view(new Level());
        press(view, GLFW.GLFW_KEY_F);
        run(view, 6, 0, 0);
        press(view, GLFW.GLFW_KEY_F);
        near(GROUND + 0.6, run(view, 1, 0, 0).position().y(), 0.02, "a bird that stands");
        Camera up = run(view, 5, 0, 0, GLFW.GLFW_KEY_SPACE);
        System.out.printf("      after 5 s of beating: %.1f m up, %.1f m on, %.1f m/s%n", up.position().y() - GROUND, startZ() - up.position().z(), view.speed());
        Check.that(up.position().y() > GROUND + 5, "only at " + (up.position().y() - GROUND) + " m");
        Check.that(view.speed() > 8 && view.speed() < 60, "goes at " + view.speed() + " m/s");
    }

    private static void keepsSpeed() {
        for (int held : new int[] {8, 100}) {
            WorldView view = bird();
            Camera from = run(view, 2, 0, 0);
            StringBuilder told = new StringBuilder();
            double before = 0, lost = 0;
            for (int i = 0; i < 500; i++) {
                Camera to = i % 100 < held ? run(view, TICK, 0, 0, GLFW.GLFW_KEY_SPACE) : run(view, TICK, 0, 0);
                // over a quarter of a second, as places are rounded
                if (i % 25 == 24) {
                    double forward = (from.position().z() - to.position().z()) / (25 * TICK), up = (to.position().y() - from.position().y()) / (25 * TICK);
                    if (i > 25) lost = Math.max(lost, before - forward);
                    before = forward;
                    from   = to;
                    if (i % 50 == 49) told.append(String.format(" %.0f/%.0f", forward, up));
                }
            }
            System.out.printf("      forward/up in m/s, space %s:%s%n", held < 100 ? "tapped each second" : "held", told);
            Check.that(lost < 1, "loses " + lost + " m/s in a quarter of a second");
        }
    }

    private static void noseUp() {
        WorldView view = bird();
        // up by about 45 degrees
        run(view, 0.75, 0, -10);
        run(view, 4, 0, 0);
        double least = 99, falls = 0;
        Camera from = run(view, TICK, 0, 0);
        for (int i = 0; i < 40; i++) {
            Camera to = run(view, 0.5, 0, 0);
            least = Math.min(least, (from.position().z() - to.position().z()) / 0.5);
            falls = Math.max(falls, (from.position().y() - to.position().y()) / 0.5);
            from  = to;
        }
        System.out.printf("      nose up: at least %.1f m/s on, at most %.1f m/s down%n", least, falls);
        Check.that(least > 3 && falls < 8, "goes on at " + least + " and falls at " + falls + " m/s");
    }

    private static void shortTicks() {
        double[] least = {1}, all = {0};
        Obstacles in = new Obstacles() {
            @Override public boolean hasGround() { return true; }
            @Override public Vec3f way(Vec3f from, Vec3f to, double seconds) { return to; }
            @Override public boolean walk(double[] feet, double[] velocity, double seconds) { return NONE.walk(feet, velocity, seconds); }
            @Override public boolean glide(double[] at, double[] velocity, double seconds) {
                least[0] = Math.min(least[0], seconds);
                all[0]  += seconds;
                return NONE.glide(at, velocity, seconds);
            }
        };
        Modes  modes  = new Modes(50, LiveSettings.of(UserSettings.DEFAULT));
        Camera camera = new Camera(new Vec3f(0, 500, 0), new Quaternion(), 70);
        for (int i = 0; i < 3; i++) {
            boolean[] down = new boolean[512];
            down[GLFW.GLFW_KEY_F] = i != 1;
            camera = modes.move(camera, new InputState(down, 0f, 0f, 0f), 0.01, in);
        }
        all[0] = 0;
        for (int i = 0; i < 1000; i++) camera = modes.move(camera, new InputState(new boolean[512], 0f, 0f, 0f), i % 4 == 0 ? 0.01 : 0.00005, in);
        Check.that(least[0] >= 0.001, "moves by " + least[0] + " seconds");
        near(2.5375, all[0], 0.001, "the seconds moved by");
    }

    private static void glides() {
        double[] far = new double[2];
        for (int k = 0; k < 2; k++) {
            WorldView view = bird();
            double seconds = k == 0 ? 0.01 : 0.004;
            Camera from = view.advance(input(0, 0), seconds).camera(), to = from;
            for (int i = 0; i < 20 / seconds; i++) to = view.advance(input(0, 0), seconds).camera();
            double along = from.position().z() - to.position().z(), down = from.position().y() - to.position().y();
            System.out.printf("      20 s of gliding: %.0f m on, %.1f m down, %.1f m/s%n", along, down, view.speed());
            Check.that(along > 8 * down && down > 0, "glides " + along + " m for " + down + " m of height");
            far[k] = along;
        }
        near(far[0], far[1], far[0] * 0.02, "the way at another tick rate");
    }

    private static void turns() {
        for (int key : new int[] {GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_A}) {
            WorldView view = bird();
            float  x  = run(view, 0.5, 0, 0).position().x();
            Camera to = run(view, 2, 0, 0, key);
            double side = key == GLFW.GLFW_KEY_D ? 1 : -1;
            Check.that(side * (to.position().x() - x) > 3, "went " + (to.position().x() - x) + " m to the right");
        }
        WorldView slow = bird(), fast = bird();
        run(slow, 0.5, 4, 0);
        run(fast, 0.5, 12, 0);
        double less = bank(slow), more = bank(fast);
        System.out.printf("      bank by the mouse: %.0f and %.0f degrees%n", less, more);
        Check.that(less > 2 && more > 1.5 * less && more < 30, "banks " + less + " and " + more + " degrees");
    }

    private static void staysBanked() {
        WorldView view = bird();
        run(view, 0.5, 12, 0);
        run(view, 1, 0, 0);
        double before = bank(view);
        run(view, 5, 0, 0);
        near(before * Math.exp(-0.6), bank(view), 1, "the bank five seconds after the mouse");
        run(view, 1, 0, 0, GLFW.GLFW_KEY_D);
        run(view, 0.3, 0, 0);
        // up and down does not end it
        run(view, 0.5, 0, 1);
        run(view, 5, 0, 0);
        near(0, bank(view), 1, "the bank five seconds after D");
        run(view, 1, 0, 0, GLFW.GLFW_KEY_D);
        run(view, TICK, 1, 0);
        run(view, 1, 0, 0);
        before = bank(view);
        run(view, 5, 0, 0);
        Check.that(before > 30, "levels itself to " + before + " although the mouse has moved");
        near(before * Math.exp(-0.6), bank(view), 1, "the bank after D and the mouse");
    }

    private static void dives() {
        WorldView view = bird();
        run(view, 3, 0, 0);
        float before = view.speed();
        run(view, 0.75, 0, 10);
        run(view, 4, 0, 0);
        float fast = view.speed();
        run(view, 0.75, 0, -10);
        run(view, 2, 0, 0);
        System.out.printf("      a dive: from %.0f to %.0f m/s, and %.0f after it%n", before, fast, view.speed());
        Check.that(fast > 3 * before && view.speed() > 0.6 * fast, "from " + before + " to " + fast + " m/s, and " + view.speed() + " after it");
    }

    private static void pace() {
        float[] speed = new float[2];
        for (int k = 0; k < 2; k++) {
            WorldView view = bird();
            if (k == 1) run(view, 0.7, 0, 0, GLFW.GLFW_KEY_RIGHT_BRACKET);
            else run(view, 0.7, 0, 0);
            run(view, 5, 0, 0, GLFW.GLFW_KEY_SPACE);
            speed[k] = view.speed();
        }
        near(2 * speed[0], speed[1], 0.05 * speed[1], "the speed at twice the pace");
    }

    /** Degrees that the right wing is down. */
    private static double bank(WorldView view) {
        var q = view.advance(input(0, 0), TICK).camera().rotation();
        return Math.toDegrees(Math.asin(-q.rotate(q, new Vec3f(1, 0, 0)).y()));
    }

    /** All but what the air makes of it in that tick, which is little. */
    private static void looksAhead() {
        for (int presses = 1; presses <= 2; presses++) {
            WorldView view = view(new Level());
            for (int i = 0; i < presses; i++) press(view, GLFW.GLFW_KEY_F);
            run(view, 1, 0, 0);
            FrameSnapshot frame = view.look(view.snapshot(1.5f), 40, 20);
            var expected = frame.rotation();
            var actual   = view.advance(input(40, 20), TICK).camera().rotation();
            for (Vec3f axis : new Vec3f[] {new Vec3f(0, 0, -1), new Vec3f(0, 1, 0)}) {
                Vec3f a = expected.rotate(expected, axis), b = actual.rotate(actual, axis);
                near(0, Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2)), 0.01, "turned otherwise as " + view.moves());
            }
        }
    }

    // ---- To set it up ------------------------------------------------------------

    private static WorldView view(Obstacles in) {
        SceneConfig config = SceneConfig.OVERWORLD.withStartPosition(new Vec3f(-2048, GROUND + 30, startZ()));
        WorldView view = new WorldView(config, UserSettings.DEFAULT, new Modes(50, LiveSettings.of(UserSettings.DEFAULT)));
        view.keepOutOf(in);
        return view;
    }

    private static float startZ() { return -9092; }

    /** One that is in the air already, with 500 m below it. */
    private static WorldView bird() {
        WorldView view = view(new Level());
        run(view, 10, 0, 0, GLFW.GLFW_KEY_Q);
        press(view, GLFW.GLFW_KEY_F);
        press(view, GLFW.GLFW_KEY_F);
        return view;
    }

    private static Camera press(WorldView view, int key) {
        run(view, TICK, 0, 0, key);
        return run(view, TICK, 0, 0);
    }

    private static Camera run(WorldView view, double seconds, float mouseX, float mouseY, int... keys) {
        Camera camera = null;
        for (int i = 0; i < Math.round(seconds / TICK); i++) camera = view.advance(input(mouseX, mouseY, keys), TICK).camera();
        return camera;
    }

    private static InputState input(float mouseX, float mouseY, int... down) {
        boolean[] keys = new boolean[GLFW.GLFW_KEY_LAST + 1];
        for (int key : down) keys[key] = true;
        return new InputState(keys, mouseX, mouseY, 0f);
    }

    private static void near(double expected, double actual, double off, String message) {
        Check.that(Math.abs(expected - actual) <= off, message + ": expected " + expected + " but was " + actual);
    }
}