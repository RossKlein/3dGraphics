package Ross.Modules.view;

import Ross.Modules.tree.V;
import Ross.Modules.math.Vec3f;

/**
 * The way down from the edge of space to a tree: a straight line that comes in from the sea, so that the coast slides into view with the
 * trees behind it. The camera looks along it all the way.
 *
 * <p>Each second takes nearly the same share off what is left of the way. So the land grows evenly in the picture, from high up as from close
 * by, and the camera gets slower by itself, but not as much as it would without {@link #PAST}.
 */
public final class Dive implements Led.Path {

    // ---- To tune ---------------------------------------------------------------
    /** Seconds that it takes. */
    public static final double SECONDS = 6;
    /** Degrees below level that it goes. */
    private static final double STEEP = 80;
    /** Metres above the tree at which it begins, and metres along the way at which it stops short of it. */
    private static final double HIGH = 12000, SHORT = 15;
    /** Degrees that the picture is high at the beginning and at the end. */
    private static final double WIDE = 110, NARROW = 50;
    /** Of what is left of the way, how much is clear all around at least. */
    private static final double CLEAR = .3;
    /**
     * Metres behind its end that it goes for, as it were. More takes from its speed high up and adds to it close to the tree: with 0 it spends
     * half of its time on the last 500 m.
     */
    private static final double PAST = 10000;
    /** How fast it begins, of the speed that it would have there, and seconds until it has all of that. */
    private static final double BEGINS = .6, GATHERS = 1.5;
    /** The same for one that comes out of another sequence. It begins higher up for that, and after those seconds it is where the other would be. */
    private static final double MOVING = 3;
    /** Seconds before the end over which it comes to rest. */
    private static final double RESTS = .3;
    // ----------------------------------------------------------------------------

    private static final double FAR = HIGH / Math.sin(Math.toRadians(STEEP));

    private final V       top, ahead;
    private final Vec3f   centre;
    private final boolean moves;

    /**
     * @param top     of the tree that it ends at
     * @param seaward which way the sea lies from there, along the ground
     */
    public Dive(V top, V seaward) { this(top, seaward, false); }

    private Dive(V top, V seaward, boolean moves) {
        this.moves  = moves;
        V      out  = new V(seaward.x(), 0, seaward.z()).unit();
        double down = Math.toRadians(STEEP);
        this.top    = top;
        this.ahead  = new V(-out.x() * Math.cos(down), -Math.sin(down), -out.z() * Math.cos(down));
        this.centre = place(top);
    }

    /** The same dive for a camera that is fast already, and slows down to it at first. */
    public Dive moving() { return new Dive(top, new V(-ahead.x(), 0, -ahead.z()), true); }

    /** The place that it leads to, which the world has to be loaded around. */
    public Vec3f centre() { return centre; }

    @Override
    public Camera at(double seconds, Camera before) {
        double part = part(seconds) - (moves ? early(seconds) : 0);
        double left = (FAR + PAST) * Math.pow((SHORT + PAST) / (FAR + PAST), part) - PAST;
        V      at   = top.plus(ahead, -left);
        double wide = Math.max(0, part);
        double fov  = WIDE + (NARROW - WIDE) * wide * wide * (3 - 2 * wide);
        return new Camera(place(at), Led.looking(ahead).rotation(), (float) fov, (float) (CLEAR * left));
    }

    /** How much of it is done, 0 to 1: evenly but for its beginning and its end. */
    private static double part(double seconds) { return Math.max(0, Math.min(1, done(seconds) / done(SECONDS))); }

    /** How much further back a moving one is, in the same measure as {@link #part}. */
    private static double early(double seconds) {
        double gathers = Math.max(0, GATHERS - seconds);
        return (MOVING - BEGINS) * gathers * gathers / (2 * GATHERS) / done(SECONDS);
    }

    /** Seconds that it would have taken to get as far if it went evenly from the first to the last. */
    private static double done(double seconds) {
        double gathers = Math.max(0, GATHERS - seconds), rests = Math.max(0, seconds - (SECONDS - RESTS));
        double lost    = (1 - BEGINS) * (GATHERS * GATHERS - gathers * gathers) / (2 * GATHERS);
        return seconds - lost - rests * rests / (2 * RESTS);
    }

    private static Vec3f place(V at) { return new Vec3f((float) at.x(), (float) at.y(), (float) at.z()); }
}
