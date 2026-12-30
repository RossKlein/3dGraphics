package Ross.Modules.texture;

import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * A picture and ever smaller copies of it, packed into a quarter of what the graphics card would take for it otherwise, in a form that it reads as it
 * is ("BC7"): 16 bytes for each block of four by four pixels. As {@link LightBlocks}, but for ordinary gamma-encoded colours. Of the ways that a block
 * may be written in, this only uses one: two colours, and for each pixel one of 16 steps between them.
 *
 * @param width  of the picture
 * @param height as {@code width}
 * @param levels the picture first, and each half as wide as the one before, down to four pixels high
 */
public record ColourBlocks(int width, int height, ByteBuffer[] levels) {

    private static final int   BYTES = 16, SMALLEST = 4;
    /** Seven bits that say which way the block is written in. */
    private static final int   MODE  = 0x40;
    private static final int[] STEPS = {0, 4, 9, 13, 17, 21, 26, 30, 34, 38, 43, 47, 51, 55, 60, 64};

    /** The light of each colour, of 65535, and back. */
    private static final int[]  LIGHT = new int[256];
    private static final byte[] CODE  = new byte[65536];

    static {
        for (int i = 0; i < 256; i++) {
            double c = i / 255.0;
            LIGHT[i] = (int) Math.round(65535 * (c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4)));
        }
        for (int i = 0; i < CODE.length; i++) {
            double l = i / 65535.0;
            CODE[i] = (byte) Math.round(255 * (l <= .0031308 ? 12.92 * l : 1.055 * Math.pow(l, 1 / 2.4) - .055));
        }
    }

    /**
     * On a worker. Takes all processors that are free.
     *
     * @param pixels red, green and blue of each, the top row first
     * @param width  twice the height, and both a power of 2
     */
    public static ColourBlocks of(ByteBuffer pixels, int width, int height) {
        if (width != 2 * height || Integer.bitCount(height) != 1 || height < SMALLEST) {
            throw new IllegalArgumentException("Has to be twice as wide as it is high, and that a power of 2: " + width + " x " + height);
        }
        ByteBuffer[] levels = new ByteBuffer[Integer.numberOfTrailingZeros(height / SMALLEST) + 1];
        ByteBuffer   from   = pixels;
        for (int level = 0; level < levels.length; level++) {
            int        across = width >> level, down = height >> level;
            ByteBuffer now    = from, to = BufferUtils.createByteBuffer(across * down).order(ByteOrder.LITTLE_ENDIAN);
            Rows.each(down / 4, row -> {
                Block block = new Block();
                for (int x = 0; x < across; x += 4) block.write(now, across, x, row * 4, to, (row * across + x) * 4);
            });
            levels[level] = to;
            if (level < levels.length - 1) from = halved(from, across, down);
        }
        return new ColourBlocks(width, height, levels);
    }

    /** Each pixel the mean of four, as light. */
    private static ByteBuffer halved(ByteBuffer from, int width, int height) {
        byte[] to = new byte[width / 2 * (height / 2) * 3];
        Rows.each(height / 2, y -> {
            for (int x = 0; x < width / 2; x++) {
                for (int c = 0; c < 3; c++) {
                    int one = (2 * y * width + 2 * x) * 3 + c, below = one + width * 3;
                    int sum = LIGHT[from.get(one) & 255] + LIGHT[from.get(one + 3) & 255] + LIGHT[from.get(below) & 255] + LIGHT[from.get(below + 3) & 255];
                    to[(y * (width / 2) + x) * 3 + c] = CODE[sum + 2 >> 2];
                }
            }
        });
        return ByteBuffer.wrap(to);
    }

    /** What is needed while blocks are worked out, one after the other. */
    private static final class Block {
        private final float[] colours = new float[48], middle = new float[3], along = new float[3];
        private final int[]   first = new int[4], last = new int[4];    // seven bits of each channel, and the lowest bit that all share

        void write(ByteBuffer pixels, int width, int x, int y, ByteBuffer to, int at) {
            middle[0] = middle[1] = middle[2] = 0;
            for (int i = 0; i < 16; i++) {
                int from = ((y + i / 4) * width + x + i % 4) * 3;
                for (int c = 0; c < 3; c++) {
                    colours[i * 3 + c] = pixels.get(from + c) & 255;
                    middle[c] += colours[i * 3 + c] / 16;
                }
            }
            spread();
            float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
            for (int i = 0; i < 48; i += 3) {
                float off = (colours[i] - middle[0]) * along[0] + (colours[i + 1] - middle[1]) * along[1] + (colours[i + 2] - middle[2]) * along[2];
                low  = Math.min(low, off);
                high = Math.max(high, off);
            }
            end(low, first);
            end(high, last);

            // The first pixel has a bit less, so that its step has to be in the lower half.
            int[] from = first, until = last;
            if (step(0, from, until) >= 8) {
                from  = last;
                until = first;
            }
            long upper = until[3];
            for (int i = 0; i < 16; i++) {
                int step = step(i, from, until);
                upper |= i == 0 ? (long) Math.min(step, 7) << 1 : (long) step << 4 * i;
            }
            long lower = MODE;
            for (int c = 0; c < 3; c++) lower |= (long) from[c] << 7 + 14 * c | (long) until[c] << 14 + 14 * c;
            // Nothing is seen through.
            lower |= 127L << 49 | 127L << 56 | (long) from[3] << 63;
            to.putLong(at, lower).putLong(at + 8, upper);
        }

        /** Has {@link #along} be the direction that the colours are spread along the most, as a unit vector. */
        private void spread() {
            float rr = 0, gg = 0, bb = 0, rg = 0, rb = 0, gb = 0;
            for (int i = 0; i < 48; i += 3) {
                float r = colours[i] - middle[0], g = colours[i + 1] - middle[1], b = colours[i + 2] - middle[2];
                rr += r * r; gg += g * g; bb += b * b;
                rg += r * g; rb += r * b; gb += g * b;
            }
            float x = .577f, y = .577f, z = .577f;
            for (int i = 0; i < 4; i++) {
                float nx = rr * x + rg * y + rb * z, ny = rg * x + gg * y + gb * z, nz = rb * x + gb * y + bb * z;
                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (length < 1e-4f) break;
                x = nx / length; y = ny / length; z = nz / length;
            }
            along[0] = x; along[1] = y; along[2] = z;
        }

        /** The colour that is nearest to the one that lies {@code off} along the spread. */
        private void end(float off, int[] to) {
            float least = Float.MAX_VALUE;
            int   best  = 0;
            for (int shared = 0; shared < 2; shared++) {
                float wrong = 0;
                for (int c = 0; c < 3; c++) {
                    float value = middle[c] + along[c] * off, miss = 2 * seven(value, shared) + shared - value;
                    wrong += miss * miss;
                }
                if (wrong < least) {
                    least = wrong;
                    best  = shared;
                }
            }
            for (int c = 0; c < 3; c++) to[c] = seven(middle[c] + along[c] * off, best);
            to[3] = best;
        }

        private static int seven(float value, int shared) { return Math.max(0, Math.min(127, Math.round((value - shared) / 2))); }

        /** Which of the steps between two colours is nearest to a pixel. */
        private int step(int pixel, int[] from, int[] until) {
            float all = 0, share = 0;
            for (int c = 0; c < 3; c++) {
                int start = 2 * from[c] + from[3], way = 2 * until[c] + until[3] - start;
                all   += way * way;
                share += (colours[pixel * 3 + c] - start) * way;
            }
            if (all == 0) return 0;
            float at = Math.max(0, Math.min(64, 64 * share / all));
            int   i  = Math.min(14, (int) (at * 15 / 64));
            while (i > 0 && STEPS[i] > at) i--;
            while (i < 14 && STEPS[i + 1] <= at) i++;
            return at - STEPS[i] > STEPS[i + 1] - at ? i + 1 : i;
        }
    }
}
