package Ross.Modules.world.terrain.noise;

/** Small curves every terrain rule is built from. */
public final class Curves {

    private Curves() { }

    /** The spec's {@code ss(a, b, x)}: 0 below a, 1 above b, smooth between. Falls instead if a is above b. */
    public static double smoothstep(double a, double b, double x) {
        double t = clamp((x - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    public static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
