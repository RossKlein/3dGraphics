package Ross.Modules.nest;

import Ross.Modules.texture.Noise;
import Ross.Modules.tree.V;

/**
 * The shape that the twigs of a nest are wound round: a bowl that is a little out of round, metres from the place on the limb that it is on. A point
 * of it is given by how far along the {@link #PROFILE} it is and by the radians round it.
 *
 * @param times that it is larger than the smallest. The floor under the eggs stays where it is
 */
record Bowl(double times) {

    /** Metres from its middle and up, from below over the rim to its floor. It goes down round the limb a little. */
    private static final double[][] PROFILE = {{0, -.12}, {.28, -.10}, {.46, .03}, {.57, .20}, {.60, .31}, {.55, .35}, {.49, .31}, {.40, .17}, {.24, .08}, {0, .06}};
    /** Share by which it is out of round. */
    private static final double UNEVEN = .10;
    private static final double FLOOR = PROFILE[PROFILE.length - 1][1];

    /** Along the profile: the top of the rim, and the middle of the floor. */
    static final double RIM = 5, END = PROFILE.length - 1;

    V at(double along, double round) {
        double at = Math.max(0, Math.min(END - .001, along)), t = at - (int) at;
        int    i  = (int) at;
        // through the points in a curve
        double[] a = PROFILE[Math.max(0, i - 1)], b = PROFILE[i], c = PROFILE[i + 1], d = PROFILE[Math.min(PROFILE.length - 1, i + 2)];
        double out = times * Math.max(0, curve(a[0], b[0], c[0], d[0], t)), up = FLOOR + times * (curve(a[1], b[1], c[1], d[1], t) - FLOOR);
        double uneven = Noise.fbm((float) (round / (2 * Math.PI)), (float) (at / 10), 9, 9, 3, .5f, 5);
        return new V(out * (1 + UNEVEN * uneven) * Math.cos(round), up + .5 * UNEVEN * out * uneven, out * (1 + UNEVEN * uneven) * Math.sin(round));
    }

    /** The unit vector away from the twigs: outwards, over the rim up, and inside to the middle and up. */
    V normal(double along, double round) {
        // a little away from the ends, where all sides meet
        double near = Math.max(.05, Math.min(END - .05, along));
        return at(near + .02, round).minus(at(near - .02, round)).cross(at(near, round + .01).minus(at(near, round - .01))).unit();
    }

    /** Metres that a step of 1 along the profile is long there. */
    double stretch(double along) {
        double near = Math.max(.05, Math.min(END - .05, along));
        return at(near + .05, 0).to(at(near - .05, 0)) / .1;
    }

    /** How far along the profile the floor is so many metres from the middle. */
    double onFloor(double radius) {
        double near = RIM + 1, far = END;
        for (int i = 0; i < 20; i++) {
            double middle = (near + far) / 2;
            V      at     = at(middle, 0);
            if (Math.hypot(at.x(), at.z()) > radius) near = middle; else far = middle;
        }
        return near;
    }

    private static double curve(double a, double b, double c, double d, double t) {
        return b + .5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)));
    }
}
