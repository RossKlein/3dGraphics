package Ross.Modules.world.terrain.placement;

/** Random numbers that follow from where they are asked for. */
final class Hash {

    private Hash() { }

    static long mix(long v) {
        v = (v ^ (v >>> 30)) * 0xBF58476D1CE4E5B9L;
        v = (v ^ (v >>> 27)) * 0x94D049BB133111EBL;
        return v ^ (v >>> 31);
    }

    static long of(long seed, long a, long b, long c) {
        return mix(mix(mix(seed + a * 0x9E3779B97F4A7C15L) + b) + c);
    }

    /** From 0 to 1. */
    static double unit(long hash) { return (hash >>> 11) * 0x1.0p-53; }

    /** Smooth noise from 0 to 1 whose values change over about {@code size} metres; mostly near the middle. */
    static double noise(long seed, int which, double x, double z, double size) {
        double gx = x / size, gz = z / size;
        long i = (long) Math.floor(gx), j = (long) Math.floor(gz);
        double fx = gx - i, fz = gz - j;
        fx *= fx * (3 - 2 * fx);
        fz *= fz * (3 - 2 * fz);
        double near = unit(of(seed, which, i, j)) * (1 - fx) + unit(of(seed, which, i + 1, j)) * fx;
        double far = unit(of(seed, which, i, j + 1)) * (1 - fx) + unit(of(seed, which, i + 1, j + 1)) * fx;
        return near * (1 - fz) + far * fz;
    }
}
