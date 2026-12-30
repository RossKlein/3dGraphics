package Ross.Modules.tree;

import Ross.Modules.math.Vec3f;

/** A point or a direction, metres, y up. */
public record V(double x, double y, double z) {

    public static final V UP = new V(0, 1, 0);

    /** The unit vector towards an azimuth, radians, and as many radians up from level. */
    public static V towards(double azimuth, double up) {
        return new V(Math.cos(azimuth) * Math.cos(up), Math.sin(up), Math.sin(azimuth) * Math.cos(up));
    }

    public V plus(V o) { return new V(x + o.x, y + o.y, z + o.z); }

    /** This and {@code k} times the other. */
    public V plus(V o, double k) { return new V(x + k * o.x, y + k * o.y, z + k * o.z); }

    public V minus(V o) { return new V(x - o.x, y - o.y, z - o.z); }

    public V times(double k) { return new V(k * x, k * y, k * z); }

    public Vec3f toVec3f() { return new Vec3f((float) x, (float) y, (float) z); }

    public double dot(V o) { return x * o.x + y * o.y + z * o.z; }

    public V cross(V o) { return new V(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x); }

    public double length() { return Math.sqrt(dot(this)); }

    public double to(V o) { return minus(o).length(); }

    public V unit() {
        double length = length();
        return length < 1e-9 ? UP : times(1 / length);
    }

    /** What of this is square to a unit vector, as a unit vector. */
    public V square(V unit) {
        V left = plus(unit, -dot(unit));
        return left.length() < 1e-3 ? new V(1, .01, .02).plus(unit, -unit.x()).unit() : left.unit();
    }
}