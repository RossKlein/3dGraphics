package Ross.Modules.texture;

import java.util.stream.IntStream;

/** Turns a painting into a {@link ColourTexture}: half its texels across, smoothed, with its mip levels. */
public final class ColourPacker {

    private ColourPacker() { }

    /**
     * @param mean     the colour that the whole is brought to, as {@code 0xRRGGBB}
     * @param relief   the share of the painting's slopes that the light is to see
     * @param gain     receives the factor by which each channel had to be multiplied
     */
    public static ColourTexture pack(Painting p, int mean, float relief, float maxSlope, float[] gain) {
        int     n = p.texels / 2;
        float[] h = halved(p.height, p.texels);
        float[][] colour = {halved(p.red, p.texels), halved(p.green, p.texels), halved(p.blue, p.texels)};
        IntStream.range(0, 3).parallel().forEach(c -> {
            float target = mean >> (16 - 8 * c) & 255, factor = 1;
            // what is cut off at white makes a second and third pass needed
            for (int pass = 0; pass < 3; pass++) {
                double sum = 0;
                for (float v : colour[c]) sum += Math.min(255, v * factor);
                factor *= (float) (target / Math.max(1, sum / colour[c].length));
            }
            gain[c] = factor;
            for (int i = 0; i < colour[c].length; i++) colour[c][i] = Math.min(255, colour[c][i] * factor);
        });

        // the edges of thin things are cliffs a texel wide, which would only glitter
        float[] soft = blurred(blurred(h, n), n);
        float[] sx = new float[n * n], sy = new float[n * n];
        float   twice = 2 * p.metres / n;
        float[] slopeX = sx, slopeY = sy;
        Rows.each(n, y -> {
            for (int x = 0, i = y * n; x < n; x++, i++) {
                slopeX[i] = limit(relief * (soft[at(x + 1, y, n)] - soft[at(x - 1, y, n)]) / twice, maxSlope);
                slopeY[i] = limit(relief * (soft[at(x, y + 1, n)] - soft[at(x, y - 1, n)]) / twice, maxSlope);
            }
        });

        float lowest = Float.MAX_VALUE, highest = -Float.MAX_VALUE;
        for (float v : h) {
            lowest  = Math.min(lowest, v);
            highest = Math.max(highest, v);
        }
        float range = Math.max(highest - lowest, 1e-6f);

        int levels = Integer.numberOfTrailingZeros(n) + 1;
        byte[][] rgba = new byte[levels][], rg = new byte[levels][];
        for (int level = 0, wide = n; level < levels; level++, wide /= 2) {
            byte[]  colours = rgba[level] = new byte[wide * wide * 4], slopes = rg[level] = new byte[wide * wide * 2];
            float[] high = h, toX = sx, toY = sy;
            float   low = lowest;
            int     across = wide;
            Rows.each(wide, y -> {
                for (int i = y * across; i < (y + 1) * across; i++) {
                    for (int c = 0; c < 3; c++) colours[i * 4 + c] = unorm(colour[c][i] / 255f);
                    colours[i * 4 + 3] = unorm((high[i] - low) / range);
                    slopes[i * 2]      = unorm(.5f + .5f * toX[i] / maxSlope);
                    slopes[i * 2 + 1]  = unorm(.5f + .5f * toY[i] / maxSlope);
                }
            });
            if (wide > 1) {
                for (int c = 0; c < 3; c++) colour[c] = halved(colour[c], wide);
                h  = halved(h, wide);
                sx = halved(sx, wide);
                sy = halved(sy, wide);
            }
        }
        return new ColourTexture(n, p.metres, maxSlope, lowest, highest, rgba, rg);
    }

    private static int at(int x, int y, int n) {
        return (y & (n - 1)) * n + (x & (n - 1));
    }

    private static float[] blurred(float[] from, int n) {
        float[] across = new float[n * n], to = new float[n * n];
        Rows.each(n, y -> {
            for (int x = 0, i = y * n; x < n; x++, i++) across[i] = .25f * from[at(x - 1, y, n)] + .5f * from[i] + .25f * from[at(x + 1, y, n)];
        });
        Rows.each(n, y -> {
            for (int x = 0, i = y * n; x < n; x++, i++) to[i] = .25f * across[at(x, y - 1, n)] + .5f * across[i] + .25f * across[at(x, y + 1, n)];
        });
        return to;
    }

    private static float limit(float x, float most) {
        return Math.max(-most, Math.min(most, x));
    }

    private static byte unorm(float x) {
        return (byte) Math.max(0, Math.min(255, Math.round(x * 255)));
    }

    private static float[] halved(float[] from, int wide) {
        int     half = wide / 2;
        float[] to   = new float[half * half];
        Rows.each(half, y -> {
            for (int x = 0; x < half; x++) {
                int i = 2 * y * wide + 2 * x;
                to[y * half + x] = .25f * (from[i] + from[i + 1] + from[i + wide] + from[i + wide + 1]);
            }
        });
        return to;
    }
}
