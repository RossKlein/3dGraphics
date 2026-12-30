package Ross.Modules.texture;

/**
 * Cellular noise that repeats: one point scattered in each cell of a lattice. Keeps what it found in the instance, so
 * one instance serves one thread.
 */
public final class Cells {

    private final int px, py, seed;

    /** Distance to the nearest point and to the border with the next cell, in cells. */
    public float f1, border;
    /** A number of its own for the cell of the nearest point. */
    public int   id;
    /** The same of the next nearest point. */
    public int   nextId;
    public float nextX, nextY;
    /** From the nearest point to the one asked about, in cells. */
    public float fromX, fromY;

    public Cells(int px, int py, int seed) {
        this.px   = px;
        this.py   = py;
        this.seed = seed;
    }

    /** The same cells for another thread. */
    public Cells copy() { return new Cells(px, py, seed); }

    /** {@code u} and {@code v} in tiles. */
    public void at(float u, float v) {
        float x = u * px, y = v * py;
        int   ix = Noise.floor(x), iy = Noise.floor(y);
        float near = 99, next = 99, nx = 0, ny = 0, mx = 0, my = 0;
        for (int j = iy - 1; j <= iy + 1; j++) {
            for (int i = ix - 1; i <= ix + 1; i++) {
                int   h  = Noise.hash(Noise.within(i, px), Noise.within(j, py), seed);
                float dx = x - i - (h & 0xFFFF) / 65536f;
                float dy = y - j - (h >>> 16) / 65536f;
                float d  = dx * dx + dy * dy;
                if (d < near) {
                    next = near; mx = nx; my = ny;
                    nextId = id;
                    near = d;    nx = dx; ny = dy;
                    id = h;
                } else if (d < next) {
                    next = d;    mx = dx; my = dy;
                    nextId = h;
                }
            }
        }
        f1    = (float) Math.sqrt(near);
        fromX = nx;
        fromY = ny;
        nextX = mx;
        nextY = my;
        // to the line half way between the two points, which keeps a crack along it the same width everywhere
        float ax = nx - mx, ay = ny - my;
        float apart = (float) Math.sqrt(ax * ax + ay * ay);
        border = apart > 1e-6f ? (next - near) / (2 * apart) : 0;
    }
}
