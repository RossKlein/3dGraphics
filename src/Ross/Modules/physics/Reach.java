package Ross.Modules.physics;

/**
 * The space around something that moves in which there have to be colliders: all that is within {@link #thick} metres of the
 * line from where it is to where it will be about a second from now.
 *
 * @param x      where it is in the world, metres, as are {@code y} and {@code z}
 * @param alongX from there to the other end of the line, metres, as are {@code alongY} and {@code alongZ}
 * @param thick  metres around the line
 * @param speed  metres per second
 */
public record Reach(double x, double y, double z, double alongX, double alongY, double alongZ, double thick, double speed) {

    /** Metres that it reaches to all sides however slow it is, and how much more at most when it is fast. */
    private static final double AROUND = 30, MOST_MORE = 30;
    /** Seconds of flight that it reaches ahead, and to the sides. */
    private static final double AHEAD = 1, ASIDE = 0.25;

    /** @param vx metres per second, as are {@code vy} and {@code vz} */
    public static Reach of(double x, double y, double z, double vx, double vy, double vz) {
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz), more = Math.min(MOST_MORE, speed * ASIDE);
        // the round end reaches further by its thickness, which is part of what is wanted ahead
        double line = speed == 0 ? 0 : Math.max(0, speed * AHEAD - more) / speed;
        return new Reach(x, y, z, vx * line, vy * line, vz * line, AROUND + more, speed);
    }

    /** The same place and way, with everything so many times as far. */
    public Reach times(double much) {
        return new Reach(x, y, z, alongX * much, alongY * much, alongZ * much, thick * much, speed);
    }

    /** Metres from it to a box, 0 if they touch. */
    public double away(Box box) {
        // how far a point of the line is from a box only falls and then rises along the line
        double from = 0, to = 1;
        for (int i = 0; i < 20 && speed > 0; i++) {
            double a = from + (to - from) / 3, b = to - (to - from) / 3;
            if (box.away(x + alongX * a, y + alongY * a, z + alongZ * a) < box.away(x + alongX * b, y + alongY * b, z + alongZ * b)) to = b;
            else from = a;
        }
        double at = (from + to) / 2;
        double line = Math.min(box.away(x, y, z), box.away(x + alongX * at, y + alongY * at, z + alongZ * at));
        return Math.max(0, line - thick);
    }

    /** Metres from it to a ball, 0 if they touch. */
    public double away(double toX, double toY, double toZ, double radius) {
        double dx = toX - x, dy = toY - y, dz = toZ - z, length = alongX * alongX + alongY * alongY + alongZ * alongZ;
        double t = length == 0 ? 0 : Math.max(0, Math.min(1, (dx * alongX + dy * alongY + dz * alongZ) / length));
        dx -= alongX * t;
        dy -= alongY * t;
        dz -= alongZ * t;
        return Math.max(0, Math.sqrt(dx * dx + dy * dy + dz * dz) - thick - radius);
    }

    /** Metres from the thing itself to a ball, 0 if it is inside. */
    public double near(double toX, double toY, double toZ, double radius) {
        double dx = toX - x, dy = toY - y, dz = toZ - z;
        return Math.max(0, Math.sqrt(dx * dx + dy * dy + dz * dz) - radius);
    }

    /** Metres from the thing itself to a box, 0 if it is inside. */
    public double near(Box box) { return box.away(x, y, z); }

    /** A box along the axes of the world, in metres. */
    public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {

        double away(double x, double y, double z) {
            double dx = Math.max(0, Math.max(minX - x, x - maxX)), dy = Math.max(0, Math.max(minY - y, y - maxY)),
                   dz = Math.max(0, Math.max(minZ - z, z - maxZ));
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }
}
