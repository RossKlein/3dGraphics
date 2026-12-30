package Ross.Modules.texture;

import java.util.SplittableRandom;
import java.util.function.Supplier;

/**
 * A square that repeats in both directions, on which things are laid: at every texel the height and the colour of what
 * lies highest there. Unlike a {@link Canvas} it has colours of its own, and none of them shaded. Sizes and places are
 * in metres, heights too; colours are {@code 0xRRGGBB}.
 */
public final class Painting {

    public final int     texels;
    public final float   metres;
    public final float[] height, red, green, blue;
    public final SplittableRandom random;
    private final int     seed;
    private final boolean repeats;
    private int uses;

    public Painting(int texels, float metres, int seed) {
        this(texels, metres, seed, true);
    }

    /** @param repeats whether what reaches over an edge goes on at the other side; otherwise it is cut off */
    public Painting(int texels, float metres, int seed, boolean repeats) {
        this.repeats = repeats;
        this.texels = texels;
        this.metres = metres;
        this.seed   = seed;
        this.height = new float[texels * texels];
        this.red    = new float[texels * texels];
        this.green  = new float[texels * texels];
        this.blue   = new float[texels * texels];
        this.random = new SplittableRandom(seed * 0x9E3779B97F4A7C15L);
    }

    // ---- Chance -----------------------------------------------------------

    /** A seed for the next use of noise, different from those before. */
    public int next() {
        return Noise.hash(seed, ++uses, 4211);
    }

    public float range(float from, float to) {
        return from + (float) random.nextDouble() * (to - from);
    }

    public float angle() {
        return range(0, (float) (2 * Math.PI));
    }

    public boolean chance(double share) {
        return random.nextDouble() < share;
    }

    public int pick(int... colours) {
        return colours[random.nextInt(colours.length)];
    }

    /** The colour a little lighter or darker, and a little off in hue. */
    public int vary(int colour, float light, float hue) {
        float l = 1 + range(-light, light);
        return rgb((colour >> 16 & 255) * (l + range(-hue, hue)), (colour >> 8 & 255) * l,
                   (colour & 255) * (l + range(-hue, hue)));
    }

    public static int rgb(float r, float g, float b) {
        return channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float c) {
        return Math.max(0, Math.min(255, Math.round(c)));
    }

    public static int mix(int from, int to, float t) {
        t = Math.max(0, Math.min(1, t));
        return rgb((from >> 16 & 255) + ((to >> 16 & 255) - (from >> 16 & 255)) * t,
                   (from >> 8 & 255) + ((to >> 8 & 255) - (from >> 8 & 255)) * t,
                   (from & 255) + ((to & 255) - (from & 255)) * t);
    }

    // ---- Spread -----------------------------------------------------------

    /** Where one thing of many is laid. */
    public interface Place {
        void at(float x, float y);
    }

    /**
     * About {@code count} places, one somewhere in each cell of a lattice, visited in no order: even all over, so that
     * a repeat has nothing to be known by.
     */
    public void scatter(int count, Place place) {
        int   across = Math.max(1, (int) Math.round(Math.sqrt(count)));
        int[] order  = new int[across * across];
        for (int i = 0; i < order.length; i++) {
            int j = random.nextInt(i + 1);
            order[i] = order[j];
            order[j] = i;
        }
        float cell = metres / across;
        for (int k : order) place.at((k % across + range(0, 1)) * cell, (k / across + range(0, 1)) * cell);
    }

    // ---- Laying -----------------------------------------------------------

    /** Texels beyond the edges are those of the other side. */
    public int index(int x, int y) {
        return Math.floorMod(y, texels) * texels + Math.floorMod(x, texels);
    }

    public float texel() {
        return metres / texels;
    }

    /** The height at a point. */
    public float heightAt(float x, float y) {
        return height[index(Noise.floor(x / texel()), Noise.floor(y / texel()))];
    }

    /** Lays one texel, if it is higher than what lies there. */
    public void put(int i, float z, int colour) {
        if (z <= height[i]) return;
        height[i] = z;
        paint(i, colour, 1);
    }

    /** Colours what lies there, by {@code share} of the way. */
    public void paint(int i, int colour, float share) {
        red[i]   += ((colour >> 16 & 255) - red[i]) * share;
        green[i] += ((colour >> 8 & 255) - green[i]) * share;
        blue[i]  += ((colour & 255) - blue[i]) * share;
    }

    /** Called for every texel within a circle. */
    public interface Spot {
        /** @param i of the texel; {@code dx} and {@code dy} from the centre, metres */
        void at(int i, float dx, float dy);
    }

    public void around(float x, float y, float radius, Spot spot) {
        float texel = texel();
        int   x0 = Noise.floor((x - radius) / texel), x1 = Noise.floor((x + radius) / texel);
        int   y0 = Noise.floor((y - radius) / texel), y1 = Noise.floor((y + radius) / texel);
        for (int ty = y0; ty <= y1; ty++) {
            if (!repeats && (ty < 0 || ty >= texels)) continue;
            float dy = (ty + .5f) * texel - y;
            for (int tx = x0; tx <= x1; tx++) {
                if (!repeats && (tx < 0 || tx >= texels)) continue;
                float dx = (tx + .5f) * texel - x;
                if (dx * dx + dy * dy <= radius * radius) spot.at(index(tx, ty), dx, dy);
            }
        }
    }

    /** Every texel, with its place in tiles. */
    public interface Field {
        void at(int i, float u, float v);
    }

    /** The same with something that only one thread at a time may use. */
    public interface FieldWith<T> {
        void at(int i, float u, float v, T own);
    }

    /** Asks on several threads at once and in no order: only that one texel may be changed, and no chance be asked for. */
    public void everywhere(Field field) {
        Rows.each(texels, y -> {
            for (int x = 0, i = y * texels; x < texels; x++, i++) field.at(i, (x + .5f) / texels, (y + .5f) / texels);
        });
    }

    /** As the other {@code everywhere}. @param own gives a thread one of its own, such as {@link Cells#copy} */
    public <T> void everywhere(Supplier<T> own, FieldWith<T> field) {
        ThreadLocal<T> owns = ThreadLocal.withInitial(own);
        Rows.each(texels, y -> {
            T mine = owns.get();
            for (int x = 0, i = y * texels; x < texels; x++, i++) field.at(i, (x + .5f) / texels, (y + .5f) / texels, mine);
        });
    }

    /** Whole cells across the tile for features of about this size. */
    public int cells(float size) {
        return Math.max(1, Math.round(metres / size));
    }
}
