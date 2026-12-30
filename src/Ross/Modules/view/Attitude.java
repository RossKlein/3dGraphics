package Ross.Modules.view;

import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;

/**
 * Which way something points and how it is tilted, in radians.
 *
 * @param heading clockwise from north, which is towards -z
 * @param pitch   of the nose above level
 * @param bank    of the right wing below level
 */
record Attitude(double heading, double pitch, double bank) {

    /** Nearly straight up or down, short of where the heading would be lost. */
    private static final double STEEPEST = Math.toRadians(85);

    static Attitude of(Quaternion rotation) {
        Vec3f ahead = rotation.rotate(rotation, new Vec3f(0, 0, -1)), up = rotation.rotate(rotation, new Vec3f(0, 1, 0)),
              right = rotation.rotate(rotation, new Vec3f(1, 0, 0));
        return new Attitude(Math.atan2(ahead.x, -ahead.z), Math.asin(Math.max(-1, Math.min(1, ahead.y))), Math.atan2(-right.y, up.y));
    }

    /** From its own space, in which it points along -z, to the world's. */
    Quaternion rotation() {
        Quaternion q    = new Quaternion();
        Quaternion turn = q.mult(q.rotation(0, 1, 0, (float) -Math.toDegrees(heading)), q.rotation(1, 0, 0, (float) Math.toDegrees(pitch)));
        return q.mult(turn, q.rotation(0, 0, 1, (float) -Math.toDegrees(bank))).normalize();
    }

    /** The same way with level wings, and not quite straight up or down. */
    Attitude level() { return new Attitude(heading, within(pitch, STEEPEST), 0); }

    /** Turned by so much, with the bank kept within {@code most} to both sides. */
    Attitude turned(double byHeading, double byPitch, double byBank, double most) {
        return new Attitude(heading + byHeading, within(pitch + byPitch, STEEPEST), within(bank + byBank, most));
    }

    double[] ahead() {
        return new double[] {Math.sin(heading) * Math.cos(pitch), Math.sin(pitch), -Math.cos(heading) * Math.cos(pitch)};
    }

    /** Out of its back. */
    double[] up() {
        double sin = Math.sin(pitch) * Math.cos(bank);
        return new double[] {Math.cos(heading) * Math.sin(bank) - Math.sin(heading) * sin, Math.cos(pitch) * Math.cos(bank),
                             Math.sin(heading) * Math.sin(bank) + Math.cos(heading) * sin};
    }

    private static double within(double angle, double most) { return Math.max(-most, Math.min(most, angle)); }
}