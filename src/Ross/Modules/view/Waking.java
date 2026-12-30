package Ross.Modules.view;

import Ross.Modules.nest.Nest;
import Ross.Modules.tree.V;
import Ross.Modules.weather.Air;

/**
 * What comes after the {@link Dive} has ended in the egg: black, and then, slowly, the world as one sees it from the nest. For now it stands for the
 * hatching, which is to take its place: whatever that is has a length, a camera for each second and a share of black, too.
 */
final class Waking implements Led.Path {

    // ---- To tune, seconds ----
    /** How long before the end of the dive it begins to get dark, how long it is black, and how long until all is light again. */
    static final double DARKENS = .25, BLACK = .5, LIGHTENS = 3;
    /** Metres above the middle of the nest that it looks from, and back from there; degrees below level that it looks, out to the sea; and high that its picture is. */
    private static final double HIGH = .8, BACK = .7, DOWN = 14, FOV = 70;
    /** Metres around it with nothing in them. */
    private static final double CLEAR = .4;

    static final double SECONDS = BLACK + LIGHTENS;

    private final Nest nest;
    private final V    seaward;

    Waking(Nest nest, V seaward) {
        this.nest    = nest;
        this.seaward = new V(seaward.x(), 0, seaward.z()).unit();
    }

    @Override
    public Camera at(double seconds, Camera before, Air air) {
        V      at   = nest.place().plus(nest.sway(air)).plus(V.UP, HIGH).plus(seaward, -BACK);
        double down = Math.toRadians(DOWN);
        V      way  = seaward.times(Math.cos(down)).plus(V.UP, -Math.sin(down));
        return new Camera(at.toVec3f(), Led.looking(way).rotation(), (float) FOV, (float) CLEAR);
    }

    /** How black the picture is, 0 to 1, by the seconds since the end of the dive, which are below 0 before that. */
    static double black(double seconds) { return smooth(1 + seconds / DARKENS) * (1 - smooth((seconds - BLACK) / LIGHTENS)); }

    private static double smooth(double x) {
        double t = Math.max(0, Math.min(1, x));
        return t * t * (3 - 2 * t);
    }
}