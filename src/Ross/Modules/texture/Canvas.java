package Ross.Modules.texture;

import java.util.SplittableRandom;

/**
 * The piece of surface a recipe works on: a height in metres and a tone of the material, on a square that repeats in both
 * directions. Points are given in tiles, u to the right and v up, and sizes in metres.
 */
public final class Canvas {

    /** A value at a point given in tiles. */
    public interface Source {
        float at(float u, float v);
    }

    public final int     texels;
    public final float   metres;
    public final int     seed;
    public final float[] height;
    /** Lightness of the material about 0; no shading. */
    public final float[] tone;

    public final SplittableRandom random;
    private int layers;

    public Canvas(int texels, float metres, int seed) {
        this.texels = texels;
        this.metres = metres;
        this.seed   = seed;
        this.height = new float[texels * texels];
        this.tone   = new float[texels * texels];
        this.random = new SplittableRandom(seed * 0x9E3779B97F4A7C15L);
    }

    /** A seed for the next use of noise, different from those before. */
    public int next() {
        return Noise.hash(seed, ++layers, 4211);
    }

    /** Whole cells across the tile for features of about this size. */
    public int cells(float size) {
        return Math.max(1, Math.round(metres / size));
    }

    /** Fractal noise whose coarsest features are about {@code size} across. */
    public Fractal fractal(float size, double gain) {
        return new Fractal(next(), cells(size), texels, gain);
    }

    public float range(float from, float to) {
        return from + (float) random.nextDouble() * (to - from);
    }

    public void add(Source source) {
        apply(height, source);
    }

    public void tint(Source source) {
        apply(tone, source);
    }

    private void apply(float[] to, Source source) {
        for (int y = 0, i = 0; y < texels; y++) {
            float v = (y + .5f) / texels;
            for (int x = 0; x < texels; x++, i++) to[i] += source.at((x + .5f) / texels, v);
        }
    }

    /** Texels beyond the edges are those of the other side. */
    public int index(int x, int y) {
        return Math.floorMod(y, texels) * texels + Math.floorMod(x, texels);
    }

    /** Called for every texel within a circle. */
    public interface Spot {
        /** @param i of the texel; {@code dx} and {@code dy} from the centre, metres */
        void at(int i, float dx, float dy);
    }

    /** Visits the texels within {@code radius} metres of a point given in metres, around the edges too. */
    public void around(float x, float y, float radius, Spot spot) {
        float texel = metres / texels;
        int   x0 = Noise.floor((x - radius) / texel), x1 = Noise.floor((x + radius) / texel);
        int   y0 = Noise.floor((y - radius) / texel), y1 = Noise.floor((y + radius) / texel);
        for (int ty = y0; ty <= y1; ty++) {
            float dy = (ty + .5f) * texel - y;
            for (int tx = x0; tx <= x1; tx++) {
                float dx = (tx + .5f) * texel - x;
                if (dx * dx + dy * dy <= radius * radius) spot.at(index(tx, ty), dx, dy);
            }
        }
    }

    /** A value of {@code field} at any point given in metres. */
    public float sample(float[] field, float x, float y) {
        float px = x / metres * texels - .5f, py = y / metres * texels - .5f;
        int   ix = Noise.floor(px), iy = Noise.floor(py);
        float fx = px - ix, fy = py - iy;
        float low  = field[index(ix, iy)]     * (1 - fx) + field[index(ix + 1, iy)]     * fx;
        float high = field[index(ix, iy + 1)] * (1 - fx) + field[index(ix + 1, iy + 1)] * fx;
        return low + (high - low) * fy;
    }
}
