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
    /** From the nearest point to the one asked about, in cells. */
    public float fromX, fromY;

    public Cells(int px, int py, int seed) {
        this.px   = px;
        this.py   = py;
        this.seed = seed;
    }

    /** {@code u} and {@code v} in tiles. */
    public void at(float u, float v) {
        float x = u * px, y = v * py;
        int   ix = Noise.floor(x), iy = Noise.floor(y);
        float near = 99, next = 99, nx = 0, ny = 0, mx = 0, my = 0;
        for (int j = iy - 1; j <= iy + 1; j++) {
            for (int i = ix - 1; i <= ix + 1; i++) {
                int   h  = Noise.hash(Math.floorMod(i, px), Math.floorMod(j, py), seed);
                float dx = x - i - (h & 0xFFFF) / 65536f;
                float dy = y - j - (h >>> 16) / 65536f;
                float d  = dx * dx + dy * dy;
                if (d < near) {
                    next = near; mx = nx; my = ny;
                    near = d;    nx = dx; ny = dy;
                    id = h;
                } else if (d < next) {
                    next = d;    mx = dx; my = dy;
                }
            }
        }
        f1    = (float) Math.sqrt(near);
        fromX = nx;
        fromY = ny;
        // to the line half way between the two points, which keeps a crack along it the same width everywhere
        float ax = nx - mx, ay = ny - my;
        float apart = (float) Math.sqrt(ax * ax + ay * ay);
        border = apart > 1e-6f ? (next - near) / (2 * apart) : 0;
    }

    /**
     * Broken faces: each point carries a tilted, slightly hollow face, and the lowest one counts. The surface has no
     * gaps, and where two faces meet there is a sharp arris.
     *
     * @param tilt  height that a face may gain or lose over one cell
     * @param level how far the faces differ in height
     * @param bowl  how hollow they are
     */
    public float faces(float u, float v, float tilt, float level, float bowl) {
        float x = u * px, y = v * py;
        int   ix = Noise.floor(x), iy = Noise.floor(y);
        float low = 1e9f;
        for (int j = iy - 1; j <= iy + 1; j++) {
            for (int i = ix - 1; i <= ix + 1; i++) {
                int   h  = Noise.hash(Math.floorMod(i, px), Math.floorMod(j, py), seed);
                float dx = x - i - (h & 0xFFFF) / 65536f;
                float dy = y - j - (h >>> 16) / 65536f;
                int   k  = h * 0x2545F491;
                float z  = level * ((k & 0x3FF) / 1023f - .5f)
                         + tilt * (dx * (((k >>> 10) & 0x3FF) / 511.5f - 1) + dy * (((k >>> 20) & 0x3FF) / 511.5f - 1))
                         + bowl * (dx * dx + dy * dy);
                if (z < low) {
                    low = z;
                    id  = h;
                }
            }
        }
        return low;
    }
}
