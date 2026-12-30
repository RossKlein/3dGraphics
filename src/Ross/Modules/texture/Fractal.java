package Ross.Modules.texture;

import java.util.Arrays;

/**
 * Fractal noise that repeats, with octaves down to two texels. Each octave's lattice is turned its own way and is about
 * 2.1 times as fine as the last, so that no two line up: a lattice whose sides are the whole-number vectors (a, -b) and
 * (b, a) still repeats after one tile. Any number of threads may ask one instance; it is fastest for points one beside the other.
 */
public final class Fractal {

    private static final double LACUNARITY = 2.13;

    private final int     octaves;
    private final int[]   a, b, seeds;
    private final float[] strength;

    /** What a thread was last told, by octave: the cell of the lattice and the gradients at its corners. The next point is mostly in the same one. */
    private static final class Last {
        final Thread  owner = Thread.currentThread();
        final int[]   ix, iy;
        final float[] corners;
        /** of the last call of {@link #noise}: the slope over the lattice */
        float dx, dy;

        Last(int octaves) {
            ix = new int[octaves];
            iy = new int[octaves];
            corners = new float[8 * octaves];
            Arrays.fill(ix, Integer.MIN_VALUE);
        }
    }

    /** By the number of the thread, which is found faster than in a {@link ThreadLocal}; that is for a thread whose place is taken. */
    private final Last[]            places = new Last[64];
    private final ThreadLocal<Last> lasts;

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
        lasts    = ThreadLocal.withInitial(() -> new Last(octaves));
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

    private Last last() {
        Thread me    = Thread.currentThread();
        int    place = (int) me.getId() & places.length - 1;
        Last   last  = places[place];
        if (last == null) return places[place] = new Last(octaves);
        return last.owner == me ? last : lasts.get();
    }

    /** About -1 to 1. */
    private float noise(Last last, int octave, float u, float v) { return noise(last, octave, u, v, false); }

    /** @param sloped whether {@link Last#dx} and {@link Last#dy} are wanted */
    private float noise(Last last, int octave, float u, float v, boolean sloped) {
        int   p = a[octave], q = b[octave], seed = seeds[octave];
        float x = p * u + q * v, y = p * v - q * u;
        int   ix = Noise.floor(x), iy = Noise.floor(y);
        float fx = x - ix, fy = y - iy;

        float[] g = last.corners;
        int     k = 8 * octave;
        if (last.ix[octave] != ix || last.iy[octave] != iy) {
            last.ix[octave] = ix;
            last.iy[octave] = iy;
            for (int c = 0; c < 4; c++) {
                int way = corner(ix + (c & 1), iy + (c >> 1), p, q, seed);
                g[k + 2 * c]     = Noise.DIR_X[way];
                g[k + 2 * c + 1] = Noise.DIR_Y[way];
            }
        }
        float ax = g[k],     ay = g[k + 1], bx = g[k + 2], by = g[k + 3];
        float cx = g[k + 4], cy = g[k + 5], ex = g[k + 6], ey = g[k + 7];

        float n00 = ax * fx + ay * fy,       n10 = bx * (fx - 1) + by * fy;
        float n01 = cx * fx + cy * (fy - 1), n11 = ex * (fx - 1) + ey * (fy - 1);
        float sx = Noise.fade(fx), sy = Noise.fade(fy);
        float k1 = n10 - n00, k2 = n01 - n00, k3 = n00 - n10 - n01 + n11;

        if (!sloped) return 1.5f * (n00 + k1 * sx + k2 * sy + k3 * sx * sy);
        float tx = 30 * fx * fx * (fx - 1) * (fx - 1), ty = 30 * fy * fy * (fy - 1) * (fy - 1);
        last.dx = 1.5f * (ax + sx * (bx - ax) + sy * (cx - ax) + sx * sy * (ax - bx - cx + ex) + tx * (k1 + k3 * sy));
        last.dy = 1.5f * (ay + sx * (by - ay) + sy * (cy - ay) + sx * sy * (ay - by - cy + ey) + ty * (k2 + k3 * sx));
        return 1.5f * (n00 + k1 * sx + k2 * sy + k3 * sx * sy);
    }

    /** The gradient of a lattice point, the same for all points that are whole tiles apart. */
    private static int corner(int i, int j, int p, int q, int seed) {
        int n = p * p + q * q;
        int s = Noise.whole(p * i - q * j, n), t = Noise.whole(q * i + p * j, n);
        return Noise.hash(i - s * p - t * q, j + s * q - t * p, seed) >>> 26;
    }

    /** Plain fractal Brownian motion, about -1 to 1. */
    public float fbm(float u, float v) {
        Last  last = last();
        float sum = 0, total = 0;
        for (int i = 0; i < octaves; i++) {
            sum   += strength[i] * noise(last, i, u, v);
            total += strength[i];
        }
        return sum / total;
    }

    /**
     * Ridged multifractal: sharp crests where the noise crosses zero, and finer crests only on the coarser ones, so the
     * ground between stays smooth. 0 to about 1.
     */
    public float ridged(float u, float v) {
        Last  last = last();
        float sum = 0, total = 0, weight = 1;
        for (int i = 0; i < octaves; i++) {
            float r = 1 - Math.abs(noise(last, i, u, v));
            r *= r * weight;
            sum   += strength[i] * r;
            total += strength[i];
            weight = Math.min(1, r * 2.2f);
        }
        return sum / total;
    }

    /** Hybrid multifractal: each octave counts as far as what is below it stands high. About 0 to 1. */
    public float hybrid(float u, float v) {
        Last  last = last();
        float sum = 0, total = 0, weight = 1;
        for (int i = 0; i < octaves; i++) {
            float signal = (noise(last, i, u, v) + .75f) * strength[i];
            sum    += weight * signal;
            total  += strength[i];
            weight  = Math.max(0, Math.min(1, weight * signal * 1.6f));
        }
        return sum / total;
    }

    /** Heterogeneous fractal: rough high up, smooth in the hollows. About 0 to 2. */
    public float hetero(float u, float v) {
        Last  last  = last();
        float value = noise(last, 0, u, v) + .7f;
        for (int i = 1; i < octaves; i++) {
            value += Math.max(0, Math.min(1.2f, value)) * (noise(last, i, u, v) * strength[i]);
        }
        return value;
    }

    /**
     * Fractal noise damped where its own slope is already steep, which leaves flat floors and sharp worn ridges.
     * About -1 to 1.
     */
    public float damped(float u, float v, float damping) {
        Last  last = last();
        float sum = 0, total = 0, sx = 0, sy = 0;
        for (int i = 0; i < octaves; i++) {
            float n = noise(last, i, u, v, true);
            // back from the turned lattice, as a direction
            float length = (float) Math.sqrt(a[i] * a[i] + b[i] * b[i]);
            sx    += (last.dx * a[i] - last.dy * b[i]) / length;
            sy    += (last.dx * b[i] + last.dy * a[i]) / length;
            sum   += strength[i] * n / (1 + damping * (sx * sx + sy * sy));
            total += strength[i];
        }
        return sum / total * 2.2f;
    }
}
