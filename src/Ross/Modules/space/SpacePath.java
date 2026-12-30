package Ross.Modules.space;

import Ross.Modules.tree.V;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The way of the camera through space in the opening, and with it where everything stands: from high above down past Jupiter, Mars, Neptune in its
 * field of rocks, the sun and the moon to the Earth, steep at first and then ever more level.
 *
 * <p>Its speed is always the same share of how far off the nearest thing is. So it slows down to go close by each of them and races through the
 * emptiness in between. It looks where it flies, but begins to turn to the next way long before it has gone by something and is done long after, so
 * that one turn flows into the next.
 */
public final class SpacePath {

    /**
     * What the camera flies past.
     *
     * @param right  radii from its path to the middle of the body, which is to the right of it, or to the left below 0
     * @param up     and how far that is above it
     * @param metres that it is from the one before, or from the beginning
     * @param turned degrees to the right that the way there goes
     * @param falls  and degrees that it goes down
     */
    private record Pass(Body body, double right, double up, double metres, double turned, double falls) { }

    // ---- All to tune.  About 1.35 radii off, a body fills half of the screen as it goes by ----
    private static final List<Pass> PASSES = List.of(
            new Pass(Body.JUPITER, -1.35,  0.20, 240e3, -30, 46),
            new Pass(Body.MARS,     0.60, -1.20, 310e3, -20, 37),
            new Pass(Body.NEPTUNE, -1.45,  0.20, 310e3,  -8, 28),
            new Pass(Body.SUN,      1.35, -0.20, 400e3,   8, 19),
            new Pass(Body.MOON,    -1.35,  0.30, 400e3,   4, 11),
            new Pass(Body.EARTH,    0,     0,    500e3,  -3,  5));

    /** Seconds that all of it takes, which sets the speed. */
    public static final double SECONDS = 20;

    /** Radii over the ground of the Earth at which it ends. */
    private static final double ENDS = 0.3;
    /**
     * How far below the ground of the Earth, in its radii, lies what sets the speed there. With 0 that is the ground itself, and the Earth is seen to
     * grow slower and slower at the end. More has it rush at the camera.
     */
    private static final double AIMS_BELOW = 0.23;
    /** Radii that are added to how far off the middle of any other body is when that sets the speed: more is faster while it goes by. */
    private static final double RUSHES = 0.2;

    /** Metres of the way, with Neptune in the middle, that lie in the field of rocks, and what counts there as the distance that sets the speed. */
    private static final double FIELD = 8000, FIELD_COUNTS = 900;

    /** Seconds before and after a moment that its place is the mean of. That rounds the corners where it passes something. */
    private static final double PLACE_ROUNDED = 0.25;
    private static final int    TAKEN = 6;    // to each side of it
    /**
     * Seconds that it begins to turn before it passes something, and until it has turned after that. The last turn, to the Earth, ends sooner, as
     * nothing is to move for a while then.
     */
    private static final double TURNS_BEFORE = 2.4, TURNED_AFTER = 2.4, TURNED_TO_EARTH = 0.75;

    // ---- Where all of it is ----------------------------------------------------

    /** The beginning, the place beside each body that it goes by, and the end; and how many metres it has come at each. */
    private static final V[]          STOPS  = new V[PASSES.size() + 1];
    private static final double[]     COMES  = new double[STOPS.length];
    private static final Map<Body, V> PLACES = new EnumMap<>(Body.class);
    /** Which of the stops is in the field. */
    private static final int          IN_FIELD = 3;

    static {
        STOPS[0] = new V(0, 0, 0);
        for (int i = 0; i < PASSES.size(); i++) {
            Pass pass = PASSES.get(i);
            STOPS[i + 1] = STOPS[i].plus(towards(pass), pass.metres);
        }
        // The rocks are in the middle, where numbers are finest. But none of it is above 0, as a world looks like a ball from high up, see Rounding.
        V middle = new V(STOPS[IN_FIELD].x(), 0, STOPS[IN_FIELD].z());
        for (int i = 0; i < STOPS.length; i++) STOPS[i] = STOPS[i].minus(middle);

        for (int i = 0; i < PASSES.size(); i++) {
            Pass pass  = PASSES.get(i);
            V    ahead = towards(pass).plus(towards(PASSES.get(Math.min(i + 1, PASSES.size() - 1)))).unit(), right = ahead.cross(V.UP).unit();
            PLACES.put(pass.body, STOPS[i + 1].plus(right, pass.right * pass.body.radius).plus(right.cross(ahead), pass.up * pass.body.radius));
        }
        int last = STOPS.length - 1;
        STOPS[last] = STOPS[last].plus(towards(PASSES.get(last - 1)), -(1 + ENDS) * Body.EARTH.radius);
        for (int i = 1; i <= last; i++) COMES[i] = COMES[i - 1] + STOPS[i].to(STOPS[i - 1]);
    }

    private static V towards(Pass pass) { return V.towards(Math.toRadians(pass.turned), -Math.toRadians(pass.falls)); }

    static V place(Body body) { return PLACES.get(body); }

    /** At a corner of the way or between two of them. @param metres that it has come */
    private static V placeAt(double metres) {
        int to = 1;
        while (to < STOPS.length - 1 && metres > COMES[to]) to++;
        return STOPS[to - 1].plus(STOPS[to].minus(STOPS[to - 1]).unit(), metres - COMES[to - 1]);
    }

    // ---- When it is where ------------------------------------------------------

    /** Metres that it has come after each of many short steps, and the seconds until then. */
    private static final double[] METRES, TIMES;
    /** Metres a second at the end. */
    private static final double   LAST_SPEED;
    /** Of the steps, as a share of the distance that sets the speed. */
    private static final double   STEP = 0.004;

    static {
        double   all = COMES[COMES.length - 1], come = 0, time = 0;
        double[] metres = new double[1 << 16], times = new double[metres.length];
        int      count  = 1;
        while (come < all) {
            // By the distance in the middle of the step.
            double step = STEP * distance(come);
            step = Math.min(STEP * distance(come + step / 2), all - come);
            time += step / distance(come + step / 2);
            come  = all - come - step < 1e-6 ? all : come + step;
            metres[count] = come;
            times[count++] = time;
        }
        METRES = Arrays.copyOf(metres, count);
        TIMES  = Arrays.copyOf(times, count);
        for (int i = 0; i < count; i++) TIMES[i] *= SECONDS / time;
        LAST_SPEED = distance(all) * time / SECONDS;
    }

    /** What sets the speed: how far off the nearest thing is, without a jump where another becomes that. */
    private static double distance(double metres) {
        V      at  = placeAt(metres);
        double sum = Math.pow(Math.max(Math.abs(metres - COMES[IN_FIELD]) - FIELD / 2, 0) + FIELD_COUNTS, -4);
        for (Pass pass : PASSES) {
            Body body = pass.body;
            sum += Math.pow(at.to(PLACES.get(body)) + (body == Body.EARTH ? AIMS_BELOW - 1 : RUSHES) * body.radius, -4);
        }
        return Math.pow(sum, -0.25);
    }

    /** The value at {@code x} of what has the values {@code ys} at the rising {@code xs}. */
    private static double between(double[] xs, double[] ys, double x) {
        int low = 0, high = xs.length - 1;
        while (high - low > 1) {
            int middle = (low + high) / 2;
            if (xs[middle] <= x) low = middle; else high = middle;
        }
        return ys[low] + (ys[high] - ys[low]) * (x - xs[low]) / (xs[high] - xs[low]);
    }

    private static double secondsAt(double metres) { return between(METRES, TIMES, metres); }

    /** The second at which it goes by each body, but the Earth. */
    private static final double[] PASSED = new double[PASSES.size() - 1];
    static { for (int i = 0; i < PASSED.length; i++) PASSED[i] = secondsAt(COMES[i + 1]); }

    /** Seconds between which it is in the field of rocks. */
    static final double FIELD_FROM = secondsAt(COMES[IN_FIELD] - FIELD / 2), FIELD_UNTIL = secondsAt(COMES[IN_FIELD] + FIELD / 2);

    /** Between these seconds it looks straight at the Earth, which is a dot still: next to nothing moves. */
    public static final double QUIET_FROM = SECONDS - 3.15, QUIET_UNTIL = SECONDS - 2.1;

    // ---- The camera ------------------------------------------------------------

    /** Where the camera is, in metres. */
    public static V eye(double seconds) {
        V      sum = new V(0, 0, 0);
        double all = 0;
        for (int i = -TAKEN; i <= TAKEN; i++) {
            double off = i / (TAKEN + 1.0), counts = 1 - off * off, at = Math.max(0, seconds + off * PLACE_ROUNDED);
            // Beyond the end it flies on, or it would brake there.
            double metres = at <= SECONDS ? between(TIMES, METRES, at) : COMES[COMES.length - 1] + (at - SECONDS) * LAST_SPEED;
            sum  = sum.plus(placeAt(metres), counts);
            all += counts;
        }
        return sum.times(1 / all);
    }

    /** Which way it looks, as a unit vector. */
    public static V ahead(double seconds) {
        V ahead = towards(PASSES.get(0));
        for (int i = 0; i < PASSED.length; i++) {
            double after = i == PASSED.length - 1 ? TURNED_TO_EARTH : TURNED_AFTER;
            ahead = ahead.plus(towards(PASSES.get(i + 1)).minus(towards(PASSES.get(i))), turned((seconds - PASSED[i] + TURNS_BEFORE) / (TURNS_BEFORE + after)));
        }
        return ahead.unit();
    }

    /** How much of a turn is done once a share of its time is over. It begins and ends gently. */
    private static double turned(double share) {
        double x = Math.max(0, Math.min(1, share));
        return x * x * (3 - 2 * x);
    }

    /** Kilometres that are left to the ground of the Earth, if that were as large as it truly is. */
    public static double kilometresLeft(double seconds) {
        return (eye(seconds).to(Body.EARTH.place()) / Body.EARTH.radius - 1) * 6371;
    }

    private SpacePath() { }
}