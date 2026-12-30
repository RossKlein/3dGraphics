package Ross.Modules.view;

import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;
import Ross.Modules.tree.V;

/**
 * Makes the flat world look like a ball from high up. The world is drawn flat as always, and the finished picture is bent as it goes to the
 * screen, by {@code res/shaders/exposure/round.glsl}, which has to do the same as {@link #flat}.
 *
 * <p>On a ball the horizon lies below eye level and there is more to see around it, so that a wider picture has to be drawn than is shown, and
 * by a camera that looks further up.
 *
 * @param seen  what is shown
 * @param drawn what has to be drawn for it, the same if the world is flat
 * @param over  height above the ball in its radii, 0 if the world is flat
 */
public record Rounding(FrameSnapshot seen, FrameSnapshot drawn, double over) {

    // ---- To tune ---------------------------------------------------------------
    /** Metres. Smaller is rounder; the real Earth has 6,371,000. */
    private static final double RADIUS = 150_000;
    /** Metres above the sea at which the world begins to be round, and from which on it is a whole ball. */
    private static final double FROM = 1000, FULL = 6000;
    /** Of its radii, the height from which on it looks no rounder. More than this needs too wide a picture, and the ball would change as one looks down. */
    private static final double MOST = 0.043;
    // ----------------------------------------------------------------------------

    /** Of the picture that is drawn, half its height at a distance of 1 at most. As much as would need more is not made rounder. */
    private static final double WIDEST = Math.tan(Math.toRadians(60));

    /** A little more than is needed, as smoothing reads beside a pixel, and as an edge may bulge between two of the points below. */
    private static final double SPARE = 1.04;

    /** Points along each edge of the picture that have to be within the one that is drawn. */
    private static final int ALONG = 16;

    public static Rounding of(FrameSnapshot seen) {
        double height = seen.cameraPos().y, t = Math.max(0, Math.min(1, (height - FROM) / (FULL - FROM)));
        double over   = Math.min(MOST, height / RADIUS * t * t * (3 - 2 * t));
        if (over <= 0) return new Rounding(seen, seen, 0);

        View found = View.of(seen, over);
        if (found.half > WIDEST) {
            double low = 0;
            for (int i = 0; i < 12; i++) {
                double middle = (low + over) / 2;
                if (View.of(seen, middle).half > WIDEST) over = middle; else low = middle;
            }
            over  = low;
            found = View.of(seen, over);
        }
        double     heading = Attitude.of(seen.rotation()).heading();
        Quaternion q       = new Quaternion();
        Quaternion turned  = q.mult(q.rotation((float) Math.cos(heading), 0, (float) Math.sin(heading), (float) Math.toDegrees(found.raised)), seen.rotation()).normalize();
        return new Rounding(seen, seen.drawnAs(turned, (float) Math.toDegrees(2 * Math.atan(found.half))), over);
    }

    /** Along an axis of the camera that is shown, in the world. */
    public Vec3f axis(float x, float y, float z) { return seen.rotation().rotate(seen.rotation(), new Vec3f(x, y, z)); }

    /** Half the height of what is shown, at a distance of 1. */
    public double half() { return half(seen); }

    private static double half(FrameSnapshot view) { return Math.tan(Math.toRadians(view.fov() / 2)); }

    /**
     * Which way the flat world has what is seen in some way on the ball.
     *
     * @param ray unit vector
     */
    static V flat(V ray, double over) {
        double across = Math.hypot(ray.x(), ray.z()), away = 1 + over;
        double below  = over * (1 + away), sunk = Math.atan(Math.sqrt(below));    // away * away - 1, and how far below eye level the horizon is
        double inside = ray.y() * ray.y() - across * across * below;              // of the rim if above 0
        if (across < 1e-6) return ray;
        double sin, down;    // of the angle from straight down
        if (ray.y() < 0 && inside > 0) {
            // Where it meets the ball, as the angle there between the foot of the camera and that place, seen from the middle.
            double sinArc = across * below / (away * -ray.y() + Math.sqrt(inside));
            double arc    = Math.asin(Math.min(1, sinArc)), part = Math.min(arc / sunk, 1);
            // As far as that along the flat ground, but the last of it goes on to the horizon.
            double tan    = arc / over / Math.max(1 - Math.pow(part, 4), 1e-6);
            down = 1 / Math.sqrt(1 + tan * tan);
            sin  = tan * down;
        } else {
            double angle = Math.PI / 2 * (Math.atan2(ray.y(), across) + sunk) / (Math.PI / 2 + sunk);    // above the horizon
            sin  = Math.cos(angle);
            down = -Math.sin(angle);
        }
        return new V(ray.x() * sin / across, -down, ray.z() * sin / across);
    }

    /**
     * What the drawing camera has to have in view.
     *
     * @param raised radians that it looks further up
     * @param half   half the height of its picture, at a distance of 1
     */
    private record View(double raised, double half) {

        static View of(FrameSnapshot seen, double over) {
            Attitude camera = Attitude.of(seen.rotation());
            double[] a      = camera.ahead(), u = camera.up();
            V        ahead  = new V(a[0], a[1], a[2]), up = new V(u[0], u[1], u[2]), right = ahead.cross(up);
            double   half   = Rounding.half(seen);
            V[]      edge   = new V[4 * ALONG];
            for (int i = 0; i < ALONG; i++) {
                double x = 2.0 * i / ALONG - 1;
                double[][] at = {{x, 1}, {1, -x}, {-x, -1}, {-1, x}};
                for (int side = 0; side < 4; side++) {
                    edge[4 * i + side] = flat(ahead.plus(right, at[side][0] * half * seen.aspect()).plus(up, at[side][1] * half).unit(), over);
                }
            }
            // The one with the smallest picture, between looking as far up and as much further as the horizon has sunk.
            V      axis = new V(Math.cos(camera.heading()), 0, Math.sin(camera.heading()));
            double low  = 0, high = Math.acos(1 / (1 + over));
            for (int i = 0; i < 24; i++) {
                double one = low + (high - low) / 3, two = high - (high - low) / 3;
                if (needed(edge, ahead, up, axis, one, seen.aspect()) <= needed(edge, ahead, up, axis, two, seen.aspect())) high = two; else low = one;
            }
            double raised = (low + high) / 2;
            return new View(raised, Math.max(half, SPARE * needed(edge, ahead, up, axis, raised, seen.aspect())));
        }

        private static double needed(V[] edge, V ahead, V up, V axis, double raised, double aspect) {
            V      a = turned(ahead, axis, raised), u = turned(up, axis, raised), r = a.cross(u);
            double most = 0;
            for (V ray : edge) {
                double away = ray.dot(a);
                most = Math.max(most, away < 0.02 ? 100 - away : Math.max(Math.abs(ray.dot(u)), Math.abs(ray.dot(r)) / aspect) / away);
            }
            return most;
        }

        private static V turned(V v, V axis, double by) {
            return v.times(Math.cos(by)).plus(axis.cross(v), Math.sin(by)).plus(axis, axis.dot(v) * (1 - Math.cos(by)));
        }
    }
}
