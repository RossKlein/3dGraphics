package Ross.Modules.texture;

import java.nio.ByteBuffer;

/**
 * Packs light that may be far brighter than white into a sixth of its size, in the form that graphics cards read as it is ("BC6H"): 16 bytes for
 * each block of four by four pixels. Of the many ways that a block may be written in, this uses the plainest: two colours, and for each pixel
 * one of 16 steps between them.
 *
 * <p>It goes by the bits of half floats, which rise nearly as the logarithm of what they stand for. So the error is a share of the light, as the
 * eye sees it.
 */
public final class LightBlocks {

    public static final int BYTES = 16;

    private static final int   MODE = 3, BITS = 10;
    private static final int[] STEPS = {0, 4, 9, 13, 17, 21, 26, 30, 34, 38, 43, 47, 51, 55, 60, 64};
    /** The largest half float that is a number. */
    private static final int   MOST = 0x7BFF;

    private LightBlocks() { }

    /**
     * @param pixels red, green and blue of each pixel, as the bits of half floats that are not below 0
     * @param width  pixels in a row, a multiple of 4
     * @param x      of the block's first pixel
     * @param y      as {@code x}
     */
    public static void write(short[] pixels, int width, int x, int y, ByteBuffer to) {
        float[] block = new float[48], middle = new float[3];
        for (int i = 0; i < 16; i++) {
            int from = ((y + i / 4) * width + x + i % 4) * 3;
            for (int c = 0; c < 3; c++) {
                // As they are before the last step of unpacking, which takes 31 / 64 of it.
                int bits = pixels[from + c];
                block[i * 3 + c] = Math.max(0, Math.min(MOST, bits)) * 64 / 31f;
                middle[c] += block[i * 3 + c] / 16;
            }
        }
        float[] along = along(block, middle);
        float   low   = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (int i = 0; i < 16; i++) {
            float at = 0;
            for (int c = 0; c < 3; c++) at += (block[i * 3 + c] - middle[c]) * along[c];
            low  = Math.min(low, at);
            high = Math.max(high, at);
        }
        int[] first = new int[3], last = new int[3], chosen = new int[16];
        for (int c = 0; c < 3; c++) {
            first[c] = packed(middle[c] + along[c] * low);
            last[c]  = packed(middle[c] + along[c] * high);
        }
        choose(block, first, last, chosen);
        // The first pixel has a bit less, so that its step has to be in the lower half.
        if (chosen[0] >= 8) {
            int[] other = first;
            first = last;
            last  = other;
            for (int i = 0; i < 16; i++) chosen[i] = 15 - chosen[i];
        }

        long lower = MODE, upper = 0;
        int  at    = 5;
        for (int[] end : new int[][] {first, last}) {
            for (int c = 0; c < 3; c++, at += BITS) {
                if (at < 64) lower |= (long) end[c] << at;
                if (at + BITS > 64) upper |= at < 64 ? (long) end[c] >>> 64 - at : (long) end[c] << at - 64;
            }
        }
        upper |= (long) chosen[0] << 1;
        for (int i = 1; i < 16; i++) upper |= (long) chosen[i] << 4 * i;
        to.putLong(lower).putLong(upper);
    }

    /** The direction that the colours of a block are spread along the most, as a unit vector. */
    private static float[] along(float[] block, float[] middle) {
        float rr = 0, gg = 0, bb = 0, rg = 0, rb = 0, gb = 0;
        for (int i = 0; i < 48; i += 3) {
            float r = block[i] - middle[0], g = block[i + 1] - middle[1], b = block[i + 2] - middle[2];
            rr += r * r; gg += g * g; bb += b * b;
            rg += r * g; rb += r * b; gb += g * b;
        }
        float x = 1, y = 1, z = 1;
        for (int i = 0; i < 6; i++) {
            float nx = rr * x + rg * y + rb * z, ny = rg * x + gg * y + gb * z, nz = rb * x + gb * y + bb * z;
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (length < 1e-6f) break;
            x = nx / length; y = ny / length; z = nz / length;
        }
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[] {x / length, y / length, z / length};
    }

    private static int packed(float value) { return Math.max(0, Math.min((1 << BITS) - 1, (int) (value / 65536 * (1 << BITS)))); }

    private static int unpacked(int value) {
        return value == 0 ? 0 : value == (1 << BITS) - 1 ? 0xFFFF : ((value << 16) + 0x8000) >> BITS;
    }

    private static void choose(float[] block, int[] first, int[] last, int[] chosen) {
        float[] steps = new float[48];
        for (int s = 0; s < 16; s++) {
            for (int c = 0; c < 3; c++) steps[s * 3 + c] = (unpacked(first[c]) * (64 - STEPS[s]) + unpacked(last[c]) * STEPS[s] + 32) >> 6;
        }
        for (int i = 0; i < 48; i += 3) {
            float least = Float.MAX_VALUE;
            for (int s = 0; s < 48; s += 3) {
                float r = block[i] - steps[s], g = block[i + 1] - steps[s + 1], b = block[i + 2] - steps[s + 2], off = r * r + g * g + b * b;
                if (off < least) {
                    least = off;
                    chosen[i / 3] = s / 3;
                }
            }
        }
    }
}