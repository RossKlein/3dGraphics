package Ross.Modules.view;

import Ross.Modules.math.Vec3f;
import Ross.Modules.nest.Nest;
import Ross.Modules.tree.V;
import Ross.Modules.weather.Air;

/** All that is played once the land is there: the {@link Dive} into the egg and the {@link Waking} after it. */
public final class Arrival implements Led.Path {

    public static final double SECONDS = Dive.SECONDS + Waking.SECONDS;

    private final Dive   dive;
    private final Waking waking;

    /** @param seaward which way the sea lies from the nest, along the ground */
    public Arrival(Nest nest, V seaward) { this(new Dive(nest, seaward), new Waking(nest, seaward)); }

    private Arrival(Dive dive, Waking waking) {
        this.dive   = dive;
        this.waking = waking;
    }

    /** The same for a camera that is fast already. */
    public Arrival moving() { return new Arrival(dive.moving(), waking); }

    /** The place that it leads to, which the world has to be loaded around. */
    public Vec3f centre() { return dive.centre(); }

    @Override
    public Camera at(double seconds, Camera before, Air air) {
        double after = seconds - Dive.SECONDS;
        return after < 0 ? dive.at(seconds, before, air) : waking.at(after, before, air);
    }

    /** How black the picture is at a second of it, 0 to 1. */
    public static double black(double seconds) { return Waking.black(seconds - Dive.SECONDS); }
}