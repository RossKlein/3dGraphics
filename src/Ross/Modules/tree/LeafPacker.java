package Ross.Modules.tree;

import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Rows;
import Ross.Modules.texture.Texture;

import java.nio.ByteBuffer;

/**
 * Turns a painting with nothing round its leaves into a {@link TreeTexture}. Two things keep leaves from looking wrong
 * from afar: where there is none the colour is that of the nearest ones, so that no dark rim creeps in, and on every mip
 * level as large a share counts as leaf as on the finest, so that crowns do not get thinner with distance.
 */
public final class LeafPacker {

    /** Metres of height to a metre. */
    public static final float MAX_SLOPE = 1f;

    /** What a shader takes for a leaf. */
    private static final float CUT = .5f;

    private LeafPacker() { }

    /** The slopes are kept half as fine as the colours. */
    public static TreeTexture pack(Painting p) {
        int n = p.texels / 2, levels = Integer.numberOfTrailingZeros(n) + 1;
        // per level: red, green and blue times the share that is leaf; that share; height and slopes the same way
        float[][][] all = new float[levels][][];
        all[0] = finest(p, n);
        for (int level = 1; level < levels; level++) {
            all[level] = new float[7][];
            for (int c = 0; c < 7; c++) all[level][c] = halved(all[level - 1][c], n >> (level - 1));
        }

        float      covered = share(all[0][3], 1);
        ByteBuffer[] colour = new ByteBuffer[levels], slope = new ByteBuffer[levels - 1];
        float[][] coarser = null;
        for (int level = levels - 1; level >= 0; level--) {
            int       wide = n >> level;
            float[][] from = all[level], to = new float[7][wide * wide];
            float     boost = boost(from[3], covered);
            float[][]  next    = coarser;
            ByteBuffer colours = colour[level] = ByteBuffer.allocateDirect(wide * wide * 4);
            Rows.each(wide, y -> {
                for (int x = 0, i = y * wide; x < wide; x++, i++) {
                    float a = from[3][i];
                    for (int c = 0; c < 7; c++) {
                        if (c == 3) continue;
                        to[c][i] = a > 0 ? from[c][i] / a
                                : next == null ? 0 : next[c][(y / 2) * (wide / 2) + x / 2];
                    }
                    for (int c = 0; c < 3; c++) colours.put(i * 4 + c, unorm(to[c][i] / 255f));
                    colours.put(i * 4 + 3, unorm(a * boost));
                }
            });
            if (level > 0) {
                ByteBuffer out = slope[level - 1] = ByteBuffer.allocateDirect(wide * wide * 4);
                for (int i = 0; i < wide * wide; i++) {
                    out.put(i * 4, unorm(.5f + .5f * to[5][i] / MAX_SLOPE));
                    out.put(i * 4 + 1, unorm(.5f + .5f * to[6][i] / MAX_SLOPE));
                    out.put(i * 4 + 2, (byte) 0);
                    out.put(i * 4 + 3, (byte) 255);
                }
            }
            coarser = to;
        }
        return new TreeTexture(new Texture(n, p.metres, MAX_SLOPE, 0, 0, colour),
                new Texture(n / 2, p.metres, MAX_SLOPE, 0, 0, slope));
    }

    private static float[][] finest(Painting p, int n) {
        float[][] out = new float[7][n * n];
        float[][] from = {p.red, p.green, p.blue};
        Rows.each(n, y -> {
            for (int x = 0, i = y * n; x < n; x++, i++) {
                for (int k = 0; k < 4; k++) {
                    int at = (2 * y + (k >> 1)) * p.texels + 2 * x + (k & 1);
                    if (p.height[at] == Spray.NOTHING) continue;
                    for (int c = 0; c < 3; c++) out[c][i] += .25f * from[c][at];
                    out[3][i] += .25f;
                    out[4][i] += .25f * p.height[at];
                }
            }
        });
        float twice = 2 * p.metres / n;
        for (int y = 1; y < n - 1; y++) {
            for (int x = 1; x < n - 1; x++) {
                int i = y * n + x;
                out[5][i] = out[3][i] * between(out, i - 1, i + 1) / twice;
                out[6][i] = out[3][i] * between(out, i - n, i + n) / twice;
            }
        }
        for (int c = 5; c < 7; c++) {
            for (int i = 0; i < n * n; i++) {
                out[c][i] = Math.max(-MAX_SLOPE, Math.min(MAX_SLOPE, out[c][i]));
            }
        }
        return out;
    }

    /** Difference in height; 0 at an edge, or where one leaf lies over another, which is no slope of either. */
    private static float between(float[][] of, int a, int b) {
        if (of[3][a] == 0 || of[3][b] == 0) return 0;
        float d = of[4][b] / of[3][b] - of[4][a] / of[3][a];
        return Math.abs(d) > .012f ? 0 : d;
    }

    private static float share(float[] alpha, float boost) {
        int in = 0;
        for (float a : alpha) if (a * boost >= CUT) in++;
        return in / (float) alpha.length;
    }

    /** By how much the shares of a level have to be multiplied for {@code covered} of it to count as leaf. */
    private static float boost(float[] alpha, float covered) {
        float low = .25f, high = 4;
        for (int i = 0; i < 12; i++) {
            float middle = (low + high) / 2;
            if (share(alpha, middle) < covered) low = middle;
            else high = middle;
        }
        return (low + high) / 2;
    }

    private static byte unorm(float x) { return (byte) Math.max(0, Math.min(255, Math.round(x * 255))); }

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