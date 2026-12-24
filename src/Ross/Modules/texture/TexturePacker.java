package Ross.Modules.texture;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Turns a canvas into the bytes of a texture, with its mip levels. A surface that needs colours of its own rather than
 * a tone would be a second kind of packing here.
 */
public final class TexturePacker {

    private TexturePacker() { }

    /** A texel of slopes, tone and height, see {@link Texture}. */
    public static Texture slopesAndTone(Canvas canvas, float maxSlope) {
        int     n = canvas.texels;
        float[] h = canvas.height;
        float[] sx = new float[n * n], sy = new float[n * n], tone = new float[n * n], high = h.clone();

        float twice = 2 * canvas.metres / n;
        for (int y = 0, i = 0; y < n; y++) {
            for (int x = 0; x < n; x++, i++) {
                sx[i] = limit((h[canvas.index(x + 1, y)] - h[canvas.index(x - 1, y)]) / twice, maxSlope);
                sy[i] = limit((h[canvas.index(x, y + 1)] - h[canvas.index(x, y - 1)]) / twice, maxSlope);
            }
        }

        double mean = 0;
        for (float t : canvas.tone) mean += t;
        mean /= n * n;
        float lowest = Float.MAX_VALUE, highest = -Float.MAX_VALUE;
        for (int i = 0; i < n * n; i++) {
            tone[i] = limit((float) (canvas.tone[i] - mean), .5f);
            lowest  = Math.min(lowest, h[i]);
            highest = Math.max(highest, h[i]);
        }
        float range = Math.max(highest - lowest, 1e-6f);

        ByteBuffer[] levels = new ByteBuffer[Integer.numberOfTrailingZeros(n) + 1];
        for (int level = 0, wide = n; level < levels.length; level++, wide /= 2) {
            ByteBuffer out = levels[level] = ByteBuffer.allocateDirect(wide * wide * 4).order(ByteOrder.nativeOrder());
            for (int i = 0; i < wide * wide; i++) {
                out.put(i * 4,     unorm(.5f + .5f * sx[i] / maxSlope));
                out.put(i * 4 + 1, unorm(.5f + .5f * sy[i] / maxSlope));
                out.put(i * 4 + 2, unorm(.5f + tone[i]));
                out.put(i * 4 + 3, unorm((high[i] - lowest) / range));
            }
            if (wide > 1) {
                // averages of slopes, not of bytes or normals: what is rough becomes flat, as it looks from afar
                sx   = halved(sx, wide);
                sy   = halved(sy, wide);
                tone = halved(tone, wide);
                high = halved(high, wide);
            }
        }
        return new Texture(n, canvas.metres, maxSlope, lowest, highest, levels);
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
        for (int y = 0; y < half; y++) {
            for (int x = 0; x < half; x++) {
                int i = 2 * y * wide + 2 * x;
                to[y * half + x] = .25f * (from[i] + from[i + 1] + from[i + wide] + from[i + wide + 1]);
            }
        }
        return to;
    }
}
