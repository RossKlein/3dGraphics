package Ross.Modules.weather;

import Ross.Modules.tree.V;

/** How far the wind moves a place on a tree: the same as {@code common/wind.glsl}, for whatever has to stay on that place. */
public final class Wind {

    private static final double GUST_SPEED = 0.7;

    private Wind() { }

    /** 0 to 1. */
    private static double gust(Air air, double x, double z) {
        x -= GUST_SPEED * air.driftX();
        z -= GUST_SPEED * air.driftZ();
        return 0.5 + 0.28 * Math.sin(x / 23 + 1.6 * Math.sin(z / 47)) + 0.22 * Math.sin(z / 17 + x / 31 + 1.1 * Math.sin(x / 13));
    }

    /**
     * Metres that a place on the wood of a tree is away from where it is without wind.
     *
     * @param foot of the tree, in the world
     * @param at   the place, metres from the foot before the tree is turned and stretched
     * @param up   metres above the foot that it is in the world
     * @param own  the tree's own number, 0 to 1
     */
    public static V sway(Air air, V foot, V at, double up, double own) {
        double gust = gust(air, foot.x(), foot.z()), wind = air.wind();
        // the whole tree
        double beat   = air.seconds() * (0.85 + 0.35 * own) + 6.2831853 * own;
        double push   = 0.20 + 0.75 * gust + (0.10 + 0.22 * gust) * Math.sin(beat), aside = 0.14 * Math.sin(0.73 * beat + 2);
        double much   = wind * up * up / 18000;
        double x      = much * (air.windX() * push - air.windZ() * aside), z = much * (air.windZ() * push + air.windX() * aside);
        // and the branch
        double out    = wind * Math.max(reach(at) - 2, 0);
        double beats  = 1.9 * air.seconds() + 0.31 * at.x() + 0.17 * at.y() + 0.37 * at.z() + 6.2831853 * own;
        double pushed = 0.026 * out * (gust - 0.3 + 0.35 * Math.sin(0.7 * beats + 1));
        return new V(x + air.windX() * pushed, 0.014 * out * Math.sin(beats), z + air.windZ() * pushed);
    }

    /** About how fast a place on a branch moves, metres a second. */
    public static double speed(Air air, V at) { return air.wind() * Math.max(reach(at) - 2, 0) * 0.015; }

    private static double reach(V at) { return Math.hypot(at.x(), at.z()) * Math.max(0, Math.min(1, 0.12 * at.y() - 0.4)); }
}