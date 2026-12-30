package Ross.Modules.space;

import Ross.Modules.tree.V;
import Ross.Modules.view.Dive;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The way of the camera through space in the opening, and with it where everything stands: from high above down past Jupiter, a belt of rocks, Mars, another
 * belt, Neptune, the sun and the moon to the Earth, steep at first and then ever more level.
 *
 * <p>It is one smooth curve, a cubic B-spline, so neither where the camera flies nor how hard it turns ever jumps. The camera looks along it, a little
 * ahead of where it is. It is faster the farther off the nearest thing is, but by far less than that is farther off, and what it is at any moment is the mean of a while,
 * so that it does not seem to brake beside each body.
 */
public final class SpacePath {

    /**
     * What the camera flies past, and a corner of the way: the curve rounds it, and the body stands beside the curve there.
     *
     * @param body   or null where the way only bends
     * @param right  radii from the curve to the middle of the body, which is to the right of it, or to the left below 0
     * @param up     and how far that is above it
     * @param metres from the corner before, or from the beginning
     * @param turned degrees to the right that the way there goes
     * @param falls  and degrees that it goes down
     * @param bends  metres before the corner, and after it, that its bend reaches: more is a wider one. Those of two corners have to fit between them
     * @param sweeps 1 if the way there is straight. Else it is one long round bend in so many pieces, see {@link #sweep}
     * @param widens how many times longer the middle ones of those are than the first and last: as many as it is faster there
     * @param leans  and how many times longer the last is than the first
     */
    private record Pass(Body body, double right, double up, double metres, double turned, double falls, double bends, int sweeps, double widens, double leans) { }

    // ---- All to tune.  About 1.3 radii off, the edge of a body stands two thirds of the way from the middle of the picture to its side ----
    // The metres are some 35 radii of the body that they lead to, or a little more to Mars as there is a belt of rocks between, so that it is a small ball already, 4 % of the picture high, while the one before goes by.
    // To the Earth they are some 40, and 1.8 %, and straight, so that it is still for a moment before it rushes at the camera.
    // Nowhere but at both ends is it straight, so that the view never stands still: a gentle bend to the left as far as Neptune, with the planets by turns lower and higher.
    // From Neptune on the way sweeps round to the sun, which so lights the planets from the side and not from behind them.
    private static final List<Pass> PASSES = all(List.of(
            new Pass(null,          0,     0,      9e3,  16, 40,  0,    1, 1.0, 1.0),
            new Pass(Body.JUPITER, -1.25, -0.15,  19e3,   0, 38,  0,    4, 1.6, 0.8),
            new Pass(Body.MARS,    -0.90,  0.85,  21e3, -18, 32,  0,    5, 1.4, 1.0),
            new Pass(Body.NEPTUNE, -1.30, -0.20,  28e3, -36, 26,  0,    5, 1.6, 1.0),
            new Pass(Body.SUN,      1.35, -0.20, 150e3, 150, 13,  0,   11, 3.5, 2.3),
            new Pass(Body.MOON,    -1.25,  0.20,  18e3, 191,  6,  6e3,  4, 1.6, 0.8),
            new Pass(Body.EARTH,    0,     0,     36e3, 193,  5,  0,    1, 1.0, 1.0)));
    /** Seconds that all of it takes, which sets the speed. */
    public static final double SECONDS = 17.5;

    /** Radii over the ground of the Earth at which it ends. */
    private static final double ENDS = 0.4;
    /**
     * How far below the ground of the Earth, in its radii, lies what sets the speed there. With 0 that is the ground itself, and the Earth is seen to
     * grow slower and slower at the end. More has it rush at the camera.
     */
    private static final double AIMS_BELOW = 0.4;

    /**
     * How much the speed goes by how far off things are: with 1 it is the same share of that everywhere, which is a hard brake beside each body, and with
     * 0 it is the same all the way. Not for the Earth, which is to rush at the camera.
     */
    private static final double BRAKES = 0.60;
    /** Metres from a body at which it slows the camera as much as the Earth does from there. More is slower at the Earth and faster everywhere else. */
    private static final double AS_EARTH = 2800;
    /** Metres that Neptune counts as nearer than it is, so that it slows the camera as much as Jupiter and Mars do. More is slower beside it. */
    private static final double NEPTUNE_NEARER = 550;

    /**
     * A belt of rocks across the way. It changes nothing about how the camera flies: only bodies slow it.
     *
     * @param after  the body that it comes after
     * @param before and the next one
     * @param share  of the way from the one to the other at which its middle is: 0.5 is halfway, less is nearer to the first
     * @param metres of the way that lie in it
     */
    private record Belt(Body after, Body before, double share, double metres) { }

    // ---- To tune ----
    private static final List<Belt> BELTS = List.of(
            new Belt(Body.JUPITER, Body.MARS,    0.35, 8000),
            new Belt(Body.MARS,    Body.NEPTUNE, 0.85, 8000));

    /** It begins as slowly as if it had just passed something this many metres off, and gains speed from there. More is a faster start. */
    private static final double BEGINS = 300;

    /** How many times faster it is at the end of the way than it would be by all else, which it gains evenly along it. More makes the second half shorter. */
    private static final double SNOWBALLS = 2.2;

    /** Degrees that the picture is high at the beginning. By the end it is as high as that of the dive which follows. */
    private static final double NARROW = 70;

    /** Seconds before and after each moment that its speed is the mean of: more has it brake and speed up more gently. */
    private static final double EASES = 0.8;

    /** Seconds ahead of where it is that it looks along the way, and to each side of that moment that it takes the mean of. */
    private static final double LOOKS_AHEAD = 0.25, LOOK_ROUNDED = 0.60;
    private static final int    TAKEN = 8;    // to each side of it

    // ---- The curve -------------------------------------------------------------

    /**
     * What draws the curve, which is pulled towards each of them but goes through none but where some lie in a line. Round each corner they stand
     * evenly, two before it and two after it, but for those of a long bend.
     */
    private static final V[]          PULLS;
    private static final Map<Body, V> PLACES = new EnumMap<>(Body.class);
    /** Pieces that each part of the curve between two pulls is measured in. */
    private static final int          PIECES = 1024;
    /** Metres along the curve until each piece. */
    private static final double[]     ALONG;
    /** The metres at which it is at each corner, and at which it ends. */
    private static final double[]     COMES = new double[PASSES.size()];
    /** Metres before the beginning and after the Earth that the curve is still there. */
    private static final double       SPARE = 5e3;

    static {
        int     count   = PASSES.size(), last = count - 1;
        V[]     corners = new V[count];
        V       from    = new V(0, 0, 0);
        for (int i = 0; i < count; i++) from = corners[i] = from.plus(towards(PASSES.get(i)), PASSES.get(i).metres);
        // Neptune is in the middle, and the rocks near it, where numbers are finest. But none of it is above 0, as a world looks like a ball from high up, see Rounding.
        V       centre  = corners[cornerOf(Body.NEPTUNE)], middle = new V(centre.x(), 0, centre.z()), begins = middle.times(-1);
        for (int i = 0; i < count; i++) corners[i] = corners[i].minus(middle);

        List<V> pulls = new ArrayList<>();
        int[]   at    = new int[count];
        for (int k = -1; k <= 1; k++) pulls.add(begins.plus(towards(PASSES.get(0)), k * SPARE));
        for (int i = 0; i < last; i++) {
            Pass pass = PASSES.get(i);
            // None to the side where a sweep has its own.
            int  first = pass.bends == 0 || pass.sweeps > 1 ? 0 : -2, until = pass.bends == 0 || PASSES.get(i + 1).sweeps > 1 ? 0 : 2;
            for (int k = first; k <= until; k++) {
                if (k == 0) at[i] = pulls.size();
                pulls.add(corners[i].plus(towards(k <= 0 ? pass : PASSES.get(i + 1)), k * pass.bends / 2));
            }
        }
        for (int k = 0; k <= 3; k++) pulls.add(corners[last].plus(towards(PASSES.get(last)), k * SPARE));
        PULLS = pulls.toArray(new V[0]);

        ALONG = new double[(PULLS.length - 3) * PIECES + 1];
        V before = curve(1);
        for (int i = 1; i < ALONG.length; i++) {
            V next = curve(1 + (double) i / PIECES);
            ALONG[i] = ALONG[i - 1] + next.to(before);
            before = next;
        }
        for (int i = 0; i < last; i++) {
            Pass pass  = PASSES.get(i);
            V    ahead = slope(at[i]).unit(), right = ahead.cross(V.UP).unit();
            COMES[i] = ALONG[(at[i] - 1) * PIECES];
            if (pass.body != null) PLACES.put(pass.body, curve(at[i]).plus(right, pass.right * pass.body.radius).plus(right.cross(ahead), pass.up * pass.body.radius));
        }
        PLACES.put(Body.EARTH, corners[last]);
        // Beyond the last pull that is not in a line with the Earth it flies straight at it.
        double straight = ALONG[(at[last - 1] + 2) * PIECES];
        COMES[last] = straight + placeAt(straight).to(corners[last]) - (1 + ENDS) * Body.EARTH.radius;
    }

    /** With each sweep taken apart into the corners that draw it. */
    private static List<Pass> all(List<Pass> passes) {
        List<Pass> all = new ArrayList<>();
        for (int i = 0; i < passes.size(); i++) {
            if (passes.get(i).sweeps > 1) sweep(passes.get(i - 1), passes.get(i), all);
            else all.add(passes.get(i));
        }
        return List.copyOf(all);
    }

    /**
     * A long bend that feels as round at its ends as in its middle. It turns by the same angle at each corner, and the corners are farther apart where
     * the camera is faster, so that it takes as long from each to the next.
     */
    private static void sweep(Pass from, Pass to, List<Pass> all) {
        double sum = 0;
        for (int i = 1; i <= to.sweeps; i++) sum += share(i, to);
        for (int i = 1; i <= to.sweeps; i++) {
            double done   = (double) i / to.sweeps, metres = to.metres * share(i, to) / sum;
            double turned = from.turned + (to.turned - from.turned) * done, falls = from.falls + (to.falls - from.falls) * done;
            all.add(i == to.sweeps ? new Pass(to.body, to.right, to.up, metres, turned, falls, to.bends, to.sweeps, 1, 1) : new Pass(null, 0, 0, metres, turned, falls, 0, to.sweeps, 1, 1));
        }
    }

    private static double share(int i, Pass to) {
        double done = (i - 0.5) / to.sweeps, wave = Math.sin(Math.PI * done);
        return (1 + (to.widens - 1) * wave * wave) * Math.pow(to.leans, done);
    }

    private static V towards(Pass pass) { return V.towards(Math.toRadians(pass.turned), -Math.toRadians(pass.falls)); }

    static V place(Body body) { return PLACES.get(body); }

    /** @param u 1 is beside the second of the pulls, 2 beside the third and so on */
    private static V curve(double u) {
        int    i = Math.max(1, Math.min(PULLS.length - 3, (int) u));
        double t = u - i, r = 1 - t;
        return PULLS[i - 1].times(r * r * r / 6).plus(PULLS[i], (3 * t * t * t - 6 * t * t + 4) / 6)
                .plus(PULLS[i + 1], (3 * r * r * r - 6 * r * r + 4) / 6).plus(PULLS[i + 2], t * t * t / 6);
    }

    /** Which way it goes there, not as a unit vector. */
    private static V slope(double u) {
        int    i = Math.max(1, Math.min(PULLS.length - 3, (int) u));
        double t = u - i, r = 1 - t;
        return PULLS[i - 1].times(-r * r / 2).plus(PULLS[i], (3 * t * t - 4 * t) / 2)
                .plus(PULLS[i + 1], (4 * r - 3 * r * r) / 2).plus(PULLS[i + 2], t * t / 2);
    }

    /** Where on the curve it has come so many metres. */
    private static double after(double metres) {
        int piece = below(ALONG, metres);
        return 1 + (piece + (metres - ALONG[piece]) / (ALONG[piece + 1] - ALONG[piece])) / PIECES;
    }

    private static V placeAt(double metres) { return curve(after(metres)); }

    // ---- When it is where ------------------------------------------------------

    /** How many moments of each second are worked out, and how many are taken to each side of one for {@link #EASES}. */
    private static final int      EASED = 500, EASE_TAKEN = 40;
    /** The metres that it has come at each of these moments, and the seconds until then. */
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
        metres = Arrays.copyOf(metres, count);
        times  = Arrays.copyOf(times, count);
        for (int i = 0; i < count; i++) times[i] *= SECONDS / time;
        LAST_SPEED = distance(all) * time / SECONDS;

        METRES = new double[(int) (SECONDS * EASED) + 1];
        TIMES  = new double[METRES.length];
        double begins = metres[1] / times[1];
        for (int i = 0; i < METRES.length; i++) {
            double at = TIMES[i] = SECONDS * i / (METRES.length - 1), sum = 0, counts = 0;
            // Not at the very beginning, which it would come before, nor at the end, where the Earth is to grow as fast as it does then.
            double wide = EASES * Math.min(1, Math.min(at / (2 * EASES), Math.max(0, SECONDS - 0.8 - at) / (2.5 * EASES)));
            for (int k = -EASE_TAKEN; k <= EASE_TAKEN; k++) {
                double off = (double) k / (EASE_TAKEN + 1), much = (1 - off * off) * (1 - off * off), then = at + off * wide;
                sum    += much * (then <= 0 ? then * begins : between(times, metres, Math.min(then, SECONDS)));
                counts += much;
            }
            METRES[i] = sum / counts;
        }
    }

    /** What sets the speed: how far off the nearest thing is, as {@link #BRAKES} has that count, without a jump where another becomes that. */
    private static double distance(double metres) {
        V      at  = placeAt(metres);
        double sum = Math.pow(counts(BEGINS + metres), -4);
        for (Pass pass : PASSES) {
            Body body = pass.body;
            if (body == null) continue;
            double off  = at.to(PLACES.get(body));
            sum += Math.pow(body == Body.EARTH ? off + (AIMS_BELOW - 1) * body.radius : counts(body == Body.NEPTUNE ? Math.max(50, off - NEPTUNE_NEARER) : off), -4);
        }
        return Math.pow(sum, -0.25) * Math.pow(SNOWBALLS, metres / COMES[COMES.length - 1]);
    }

    private static double counts(double metres) { return AS_EARTH * Math.pow(metres / AS_EARTH, BRAKES); }

    /** The last of the rising {@code xs}, but for the very last, that is not above {@code x}. */
    private static int below(double[] xs, double x) {
        int low = 0, high = xs.length - 1;
        while (high - low > 1) {
            int middle = (low + high) / 2;
            if (xs[middle] <= x) low = middle; else high = middle;
        }
        return low;
    }

    /** The value at {@code x} of what has the values {@code ys} at the rising {@code xs}. */
    private static double between(double[] xs, double[] ys, double x) {
        int low = below(xs, x);
        return ys[low] + (ys[low + 1] - ys[low]) * (x - xs[low]) / (xs[low + 1] - xs[low]);
    }

    private static double secondsAt(double metres) { return between(METRES, TIMES, metres); }

    /** Beyond the end it flies on, or it would brake there. */
    private static double metresAt(double seconds) {
        return seconds <= SECONDS ? between(TIMES, METRES, Math.max(0, seconds)) : COMES[COMES.length - 1] + (seconds - SECONDS) * LAST_SPEED;
    }

    /** The second at which it goes by a body, or comes to the Earth. */
    static double passes(Body body) { return secondsAt(comes(body)); }

    /** The metres after which it does. */
    private static double comes(Body body) { return COMES[cornerOf(body)]; }

    private static int cornerOf(Body body) {
        for (int i = 0; i < PASSES.size(); i++) if (PASSES.get(i).body == body) return i;
        throw new IllegalArgumentException("It does not go by " + body);
    }

    /** How many belts of rocks there are. */
    static final int BELT_COUNT = 2;

    /** The second at which it has come through some share of a belt, the first of which is 0: with 0 it comes into it, and with 1 it leaves it. */
    static double inBelt(int number, double share) {
        Belt   belt = BELTS.get(number);
        double from = comes(belt.after);
        return secondsAt(from + (comes(belt.before) - from) * belt.share + belt.metres * (share - 0.5));
    }

    /** Between these seconds the moon is gone and it looks straight at the Earth, which is a dot still: next to nothing moves. */
    public static final double QUIET_FROM = SECONDS - 1.6, QUIET_UNTIL = SECONDS - 0.8;

    // ---- The camera ------------------------------------------------------------

    /** Where the camera is, in metres. */
    public static V eye(double seconds) { return placeAt(metresAt(seconds)); }

    /** Which way it looks, as a unit vector: along the way, and into a bend a little before it flies into it. */
    public static V ahead(double seconds) {
        V sum = new V(0, 0, 0);
        for (int i = -TAKEN; i <= TAKEN; i++) {
            double off = i / (TAKEN + 1.0), counts = (1 - off * off) * (1 - off * off);
            sum = sum.plus(slope(after(metresAt(seconds + LOOKS_AHEAD + off * LOOK_ROUNDED))).unit(), counts);
        }
        return sum.unit();
    }

    /** Degrees that the picture is high. It widens slowly, and no more at the end, or the Earth would seem to grow more slowly there. */
    public static double high(double seconds) {
        double done = Math.max(0, Math.min(1, seconds / SECONDS));
        return NARROW + (Dive.WIDE - NARROW) * done * done * (3 - 2 * done);
    }

    /** Kilometres that are left to the ground of the Earth, if that were as large as it truly is. */
    public static double kilometresLeft(double seconds) {
        return (eye(seconds).to(Body.EARTH.place()) / Body.EARTH.radius - 1) * 6371;
    }

    private SpacePath() { }
}
