package Ross.Modules.view;

import Ross.Modules.math.Vec3f;
import Ross.Modules.nest.Egg;
import Ross.Modules.nest.Nest;
import Ross.Modules.tree.V;
import Ross.Modules.weather.Air;

/**
 * The way down from the edge of space to an egg in a nest: a straight line that comes in from the sea, so that the coast slides into view with
 * the trees behind it. The camera looks along it all the way.
 *
 * <p>Each second takes nearly the same share off what is left of the way. So the land grows evenly in the picture, from high up as from close
 * by, and the camera gets slower by itself, but not as much as it would without {@link #PAST}. The last metres are a part of their own: the nest
 * comes up, hangs there for a moment, and then the egg grows faster and faster until there is nothing else.
 */
public final class Dive implements Led.Path {

    // ---- To tune ---------------------------------------------------------------
    /** Seconds that it takes to the treetops, from there until it is slowest, before the nest, and from there into the egg. */
    private static final double FALLS = 4, BRAKES = .65, ENTERS = 1.52;
    /** Degrees below level that it goes. */
    private static final double STEEP = 80;
    /** Metres above the egg at which it begins, and metres along the way that are left for the approach. */
    private static final double HIGH = 12000, SHORT = 30;
    /** Degrees that the picture is high at the beginning and at the end. */
    public static final double WIDE = 110;
    private static final double NARROW = 50;
    /** Of what is left of the way, how much is clear all around at least. */
    private static final double CLEAR = .3;
    /**
     * Metres behind its end that it goes for, as it were. More takes from its speed high up and adds to it close to the tree: with 0 it spends
     * half of its time on the last 500 m.
     */
    private static final double PAST = 12500;
    /** How fast it begins, of the speed that it would have there, and seconds until it has all of that. */
    private static final double BEGINS = .6, GATHERS = 1.5;
    /** The same for one that comes out of another sequence. It begins higher up for that, and after those seconds it is where the other would be. */
    private static final double MOVING = 3;
    /** Seconds before the approach over which it slows down for that. */
    private static final double RESTS = .3;
    /**
     * Metres from the egg at which it is slowest, and by how much things grow in the picture there: 1 is by a factor of 2.7 in each second.
     * It comes in at about 14, and ends at 10.
     */
    private static final double SEES = 2.2, LINGERS = .8;
    /** Metres that are left to the shell at the end, when all is black. The egg covers the picture from 4 cm on. */
    private static final double ENDS = .005;
    // ----------------------------------------------------------------------------

    /** Seconds that all of it takes. */
    public static final double SECONDS = FALLS + BRAKES + ENTERS;

    /**
     * How much faster than at its slowest it is as it comes in, and as it ends. It brakes with the third power of the time that is left for that, so
     * hard at first that it is nearly at rest for a while, and gets faster with the square.
     */
    private static final double COMES = 4 * (Math.log(SHORT / SEES) / BRAKES - LINGERS), LEAVES = 3 * (Math.log(SEES / ENDS) / ENTERS - LINGERS);

    private static final double FAR = HIGH / Math.sin(Math.toRadians(STEEP));

    private final Nest    nest;
    private final V       ahead, end;
    private final boolean moves;

    /** @param seaward which way the sea lies from the nest, along the ground */
    public Dive(Nest nest, V seaward) { this(nest, ahead(seaward), false); }

    private Dive(Nest nest, V ahead, boolean moves) {
        this.nest  = nest;
        this.ahead = ahead;
        this.moves = moves;
        Egg egg    = Egg.ALL.get(0);
        this.end   = nest.place().plus(egg.middle()).plus(ahead, -egg.reach(ahead.times(-1)));
    }

    /** Which way it goes, as a unit vector. */
    public static V ahead(V seaward) {
        V      out  = new V(seaward.x(), 0, seaward.z()).unit();
        double down = Math.toRadians(STEEP);
        return new V(-out.x() * Math.cos(down), -Math.sin(down), -out.z() * Math.cos(down));
    }

    /** The same dive for a camera that is fast already, and slows down to it at first. */
    public Dive moving() { return new Dive(nest, ahead, true); }

    /** The place that it leads to, which the world has to be loaded around. */
    public Vec3f centre() { return end.toVec3f(); }

    @Override
    public Camera at(double seconds, Camera before, Air air) {
        double part = part(seconds) - (moves ? early(seconds) : 0);
        double left = seconds < FALLS ? (FAR + PAST) * Math.pow((SHORT + PAST) / (FAR + PAST), part) - PAST : approach(seconds - FALLS - BRAKES);
        // with the egg, which the wind moves by more than its own size
        V      at   = end.plus(nest.sway(air)).plus(ahead, -left);
        double wide = Math.max(0, part);
        double fov  = WIDE + (NARROW - WIDE) * wide * wide * (3 - 2 * wide);
        return new Camera(at.toVec3f(), Led.looking(ahead).rotation(), (float) fov, (float) (CLEAR * left));
    }

    // ---- To the treetops -------------------------------------------------------

    /** How much of the way there is done, 0 to 1: evenly but for its beginning and its end. */
    private static double part(double seconds) { return Math.max(0, Math.min(1, done(Math.min(seconds, FALLS)) / done(FALLS))); }

    /** How much further back a moving one is, in the same measure as {@link #part}. */
    private static double early(double seconds) {
        double gathers = Math.max(0, GATHERS - seconds);
        return (MOVING - BEGINS) * gathers * gathers / (2 * GATHERS) / done(FALLS);
    }

    /** Seconds that it would have taken to get as far if it went evenly from the first to the last. */
    private static double done(double seconds) {
        double gathers = Math.max(0, GATHERS - seconds), rests = Math.max(0, seconds - (FALLS - RESTS));
        double lost    = (1 - BEGINS) * (GATHERS * GATHERS - gathers * gathers) / (2 * GATHERS);
        return seconds - lost - (1 - KEEPS) * rests * rests / (2 * RESTS);
    }

    /** Of its speed, how much it keeps, so that it goes over into the approach without a jolt. */
    private static final double KEEPS = keeps();

    private static double keeps() {
        double even   = FALLS - (1 - BEGINS) * GATHERS / 2 - RESTS / 2;    // done, but for what is kept
        double wanted = SHORT * (LINGERS + COMES), whole = (SHORT + PAST) * Math.log((FAR + PAST) / (SHORT + PAST));
        return wanted * even / (whole - wanted * RESTS / 2);
    }

    // ---- From there to the egg -------------------------------------------------

    /** Metres that are left so many seconds after it was slowest, or before that if they are below 0. */
    private static double approach(double seconds) {
        double off = seconds < 0 ? seconds / BRAKES : Math.min(1, seconds / ENTERS);
        double powers = seconds < 0 ? BRAKES * (LINGERS * off - COMES * off * off * off * off / 4) : ENTERS * (LINGERS * off + LEAVES * off * off * off / 3);
        return SEES * Math.exp(-powers);
    }
}