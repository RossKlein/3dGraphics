package Ross.Modules.texture;

/**
 * Fractal noise that repeats, with octaves down to two texels. Each octave's lattice is turned its own way and is about
 * 2.1 times as fine as the last, so that no two line up: a lattice whose sides are the whole-number vectors (a, -b) and
 * (b, a) still repeats after one tile. Keeps scratch in the instance, so one instance serves one thread.
 */
public final class Fractal {

    private static final double LACUNARITY = 2.13;

    private final int     octaves;
    private final int[]   a, b, seeds;
    private final float[] strength;

    /** of the last call of {@link #noise}: the slope over the lattice */
    private float dx, dy;

    /**
     * @param cells   of the coarsest octave across a tile
     * @param texels  of the texture across a tile; no octave is finer than two of them
     * @param gain    strength of each octave against the one before
     */
    public Fractal(int seed, double cells, int texels, double gain) {
        int count = 1;
        for (double f = cells * LACUNARITY; f <= texels / 2.0 * 1.1; f *= LACUNARITY) count++;
        octaves  = count;
        a        = new int[count];
        b        = new int[count];
        seeds    = new int[count];
        strength = new float[count];
        double f = cells, s = 1;
        for (int i = 0; i < count; i++, f *= LACUNARITY, s *= gain) {
            double turn = Noise.unit(i, 17, seed) * Math.PI / 2;
            a[i] = (int) Math.round(f * StrictMath.cos(turn));
            b[i] = (int) Math.round(f * StrictMath.sin(turn));
            if (a[i] == 0 && b[i] == 0) a[i] = 1;
            seeds[i]    = Noise.hash(seed, i, 911);
            strength[i] = (float) s;
        }
    }

    /** About -1 to 1. */
    private float noise(int octave, float u, float v) {
        int   p = a[octave], q = b[octave], seed = seeds[octave];
        float x = p * u + q * v, y = p * v - q * u;
        int   ix = Noise.floor(x), iy = Noise.floor(y);
        float fx = x - ix, fy = y - iy;

        int g00 = corner(ix, iy, p, q, seed),     g10 = corner(ix + 1, iy, p, q, seed);
        int g01 = corner(ix, iy + 1, p, q, seed), g11 = corner(ix + 1, iy + 1, p, q, seed);
        float ax = Noise.DIR_X[g00], ay = Noise.DIR_Y[g00], bx = Noise.DIR_X[g10], by = Noise.DIR_Y[g10];
        float cx = Noise.DIR_X[g01], cy = Noise.DIR_Y[g01], ex = Noise.DIR_X[g11], ey = Noise.DIR_Y[g11];

        float n00 = ax * fx + ay * fy,       n10 = bx * (fx - 1) + by * fy;
        float n01 = cx * fx + cy * (fy - 1), n11 = ex * (fx - 1) + ey * (fy - 1);
        float sx = Noise.fade(fx), sy = Noise.fade(fy);
        float tx = 30 * fx * fx * (fx - 1) * (fx - 1), ty = 30 * fy * fy * (fy - 1) * (fy - 1);
        float k1 = n10 - n00, k2 = n01 - n00, k3 = n00 - n10 - n01 + n11;

        dx = 1.5f * (ax + sx * (bx - ax) + sy * (cx - ax) + sx * sy * (ax - bx - cx + ex) + tx * (k1 + k3 * sy));
        dy = 1.5f * (ay + sx * (by - ay) + sy * (cy - ay) + sx * sy * (ay - by - cy + ey) + ty * (k2 + k3 * sx));
        return 1.5f * (n00 + k1 * sx + k2 * sy + k3 * sx * sy);
    }

    /** The gradient of a lattice point, the same for all points that are whole tiles apart. */
    private static int corner(int i, int j, int p, int q, int seed) {
        int n = p * p + q * q;
        int s = Math.floorDiv(p * i - q * j, n), t = Math.floorDiv(q * i + p * j, n);
        return Noise.hash(i - s * p - t * q, j + s * q - t * p, seed) >>> 26;
    }

    /** Plain fractal Brownian motion, about -1 to 1. */
    public float fbm(float u, float v) {
        float sum = 0, total = 0;
        for (int i = 0; i < octaves; i++) {
            sum   += strength[i] * noise(i, u, v);
            total += strength[i];
        }
        return sum / total;
    }

    /**
     * Ridged multifractal: sharp crests where the noise crosses zero, and finer crests only on the coarser ones, so the
     * ground between stays smooth. 0 to about 1.
     */
    public float ridged(float u, float v) {
        float sum = 0, total = 0, weight = 1;
        for (int i = 0; i < octaves; i++) {
            float r = 1 - Math.abs(noise(i, u, v));
            r *= r * weight;
            sum   += strength[i] * r;
            total += strength[i];
            weight = Math.min(1, r * 2.2f);
        }
        return sum / total;
    }

    /** Hybrid multifractal: each octave counts as far as what is below it stands high. About 0 to 1. */
    public float hybrid(float u, float v) {
        float sum = 0, total = 0, weight = 1;
        for (int i = 0; i < octaves; i++) {
            float signal = (noise(i, u, v) + .75f) * strength[i];
            sum    += weight * signal;
            total  += strength[i];
            weight  = Math.max(0, Math.min(1, weight * signal * 1.6f));
        }
        return sum / total;
    }

    /** Heterogeneous fractal: rough high up, smooth in the hollows. About 0 to 2. */
    public float hetero(float u, float v) {
        float value = noise(0, u, v) + .7f;
        for (int i = 1; i < octaves; i++) {
            value += Math.max(0, Math.min(1.2f, value)) * (noise(i, u, v) * strength[i]);
        }
        return value;
    }

    /**
     * Fractal noise damped where its own slope is already steep, which leaves flat floors and sharp worn ridges.
     * About -1 to 1.
     */
    public float damped(float u, float v, float damping) {
        float sum = 0, total = 0, sx = 0, sy = 0;
        for (int i = 0; i < octaves; i++) {
            float n = noise(i, u, v);
            // back from the turned lattice, as a direction
            float length = (float) Math.sqrt(a[i] * a[i] + b[i] * b[i]);
            sx    += (dx * a[i] - dy * b[i]) / length;
            sy    += (dx * b[i] + dy * a[i]) / length;
            sum   += strength[i] * n / (1 + damping * (sx * sx + sy * sy));
            total += strength[i];
        }
        return sum / total * 2.2f;
    }
}
