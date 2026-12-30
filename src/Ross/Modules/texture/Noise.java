package Ross.Modules.texture;

/**
 * Gradient noise that repeats. Points are in tiles, one tile being the whole texture, and every frequency is a whole
 * number of lattice cells, so the far edge of a texture meets the near one.
 */
public final class Noise {

    static final float[] DIR_X = new float[64];
    static final float[] DIR_Y = new float[64];

    static {
        for (int i = 0; i < 64; i++) {
            DIR_X[i] = (float) StrictMath.cos(i * Math.PI / 32);
            DIR_Y[i] = (float) StrictMath.sin(i * Math.PI / 32);
        }
    }

    private Noise() { }

    public static int hash(int x, int y, int seed) {
        int h = x * 0x27d4eb2d ^ y * 0x165667b1 ^ seed * 0x9e3779b9;
        h = (h ^ (h >>> 15)) * 0x85ebca6b;
        h = (h ^ (h >>> 13)) * 0xc2b2ae35;
        return h ^ (h >>> 16);
    }

    /** In [0, 1). */
    public static float unit(int x, int y, int seed) {
        return (hash(x, y, seed) >>> 8) * 0x1p-24f;
    }

    public static int floor(float x) {
        int i = (int) x;
        return x < i ? i - 1 : i;
    }

    /** As {@link Math#floorDiv}, faster for what is mostly within the first tile. */
    static int whole(int x, int size) { return x >= 0 && x < size ? 0 : Math.floorDiv(x, size); }

    /** As {@link Math#floorMod}, faster for what is mostly within the first tile. */
    static int within(int x, int size) { return x >= 0 && x < size ? x : Math.floorMod(x, size); }

    public static float smooth(float from, float to, float x) {
        float t = (x - from) / (to - from);
        t = t < 0 ? 0 : t > 1 ? 1 : t;
        return t * t * (3 - 2 * t);
    }

    /**
     * About -1 to 1, straight to the axes, so that the two frequencies may differ and draw the noise out.
     * {@code u} and {@code v} are in tiles, {@code fx} and {@code fy} cells to a tile.
     */
    public static float gradient(float u, float v, int fx, int fy, int seed) {
        float x = u * fx, y = v * fy;
        int   ix = floor(x), iy = floor(y);
        float dx = x - ix, dy = y - iy;
        int   x0 = within(ix, fx), y0 = within(iy, fy);
        int   x1 = x0 + 1 == fx ? 0 : x0 + 1, y1 = y0 + 1 == fy ? 0 : y0 + 1;

        float a = dot(x0, y0, seed, dx,     dy);
        float b = dot(x1, y0, seed, dx - 1, dy);
        float c = dot(x0, y1, seed, dx,     dy - 1);
        float d = dot(x1, y1, seed, dx - 1, dy - 1);

        float sx = fade(dx), sy = fade(dy);
        float low = a + (b - a) * sx;
        return (low + (c + (d - c) * sx - low) * sy) * 1.5f;
    }

    public static float fade(float t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static float dot(int x, int y, int seed, float dx, float dy) {
        int i = hash(x, y, seed) >>> 26;
        return DIR_X[i] * dx + DIR_Y[i] * dy;
    }

    /** Octaves of {@link #gradient}, each twice as fine and {@code gain} as strong. About -1 to 1. */
    public static float fbm(float u, float v, int fx, int fy, int octaves, float gain, int seed) {
        float sum = 0, strength = 1, total = 0;
        for (int i = 0; i < octaves; i++, fx *= 2, fy *= 2, strength *= gain) {
            sum   += strength * gradient(u, v, fx, fy, seed + i);
            total += strength;
        }
        return sum / total;
    }
}
