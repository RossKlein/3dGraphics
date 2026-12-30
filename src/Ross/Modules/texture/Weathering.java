package Ross.Modules.texture;

/** What time does to a finished surface: crumbling, water and knocks. All of it wraps round the edges. */
public final class Weathering {

    private Weathering() { }

    /**
     * Thermal weathering: wherever the surface is steeper than {@code steepest}, material slides down to the
     * neighbours and settles there.
     */
    public static void crumble(Canvas canvas, float steepest, int rounds) {
        int     n = canvas.texels;
        float[] h = canvas.height, moved = new float[h.length];
        float   most = steepest * canvas.metres / n;
        int[]   to = new int[4];
        float[] over = new float[4];
        for (int round = 0; round < rounds; round++) {
            System.arraycopy(h, 0, moved, 0, h.length);
            for (int y = 0, i = 0; y < n; y++) {
                for (int x = 0; x < n; x++, i++) {
                    to[0] = x == 0 ? i + n - 1 : i - 1;
                    to[1] = x == n - 1 ? i - n + 1 : i + 1;
                    to[2] = y == 0 ? i + n * (n - 1) : i - n;
                    to[3] = y == n - 1 ? i - n * (n - 1) : i + n;
                    float sum = 0, worst = 0;
                    for (int k = 0; k < 4; k++) {
                        over[k] = Math.max(0, h[i] - h[to[k]] - most);
                        sum  += over[k];
                        worst = Math.max(worst, over[k]);
                    }
                    if (sum == 0) continue;
                    float share = worst * .4f / sum;
                    for (int k = 0; k < 4; k++) {
                        moved[to[k]] += over[k] * share;
                        moved[i]     -= over[k] * share;
                    }
                }
            }
            System.arraycopy(moved, 0, h, 0, h.length);
        }
    }

    /**
     * Drops of water that run down the surface, take stone where they speed up and leave it where they slow, which
     * wears grooves.
     *
     * @param wear share of what a drop could carry that it takes up at a step
     */
    public static void rain(Canvas canvas, int drops, float wear) {
        float texel = canvas.metres / canvas.texels;
        float[] h = canvas.height;
        for (int d = 0; d < drops; d++) {
            float x = canvas.range(0, canvas.texels), y = canvas.range(0, canvas.texels);
            float dx = 0, dy = 0, speed = 1, load = 0;
            for (int step = 0; step < 90; step++) {
                int   ix = Noise.floor(x), iy = Noise.floor(y);
                float fx = x - ix, fy = y - iy;
                int a = canvas.index(ix, iy), b = canvas.index(ix + 1, iy);
                int c = canvas.index(ix, iy + 1), e = canvas.index(ix + 1, iy + 1);
                float here = h[a] * (1 - fx) * (1 - fy) + h[b] * fx * (1 - fy) + h[c] * (1 - fx) * fy + h[e] * fx * fy;
                float gx = (h[b] - h[a]) * (1 - fy) + (h[e] - h[c]) * fy;
                float gy = (h[c] - h[a]) * (1 - fx) + (h[e] - h[b]) * fx;
                // down the slope, but with some way of its own; on a wall it runs down
                dx = dx * .25f - gx / texel * .75f;
                dy = dy * .25f - gy / texel * .75f - .25f;
                float length = (float) Math.sqrt(dx * dx + dy * dy);
                if (length < 1e-6f) break;
                x += dx / length;
                y += dy / length;
                float fall = here - canvas.sample(h, x * texel, y * texel);
                float room = Math.max(fall, .1f * texel) * speed * 3;
                float take = fall < 0 || load > room
                        ? -(fall < 0 ? Math.min(load, -fall) : (load - room) * .2f)
                        : Math.min((room - load) * wear, fall);
                load += take;
                h[a] -= take * (1 - fx) * (1 - fy);
                h[b] -= take * fx * (1 - fy);
                h[c] -= take * (1 - fx) * fy;
                h[e] -= take * fx * fy;
                speed = Math.min(3, (float) Math.sqrt(Math.max(.05f, speed * speed + fall / texel)));
            }
        }
    }

    /** Knocks flat chips off where the surface stands out most sharply. */
    public static void chip(Canvas canvas, int count, float size, float deep) {
        float texel = canvas.metres / canvas.texels;
        int   reach = Math.max(2, Math.round(size / texel / 2));
        float[] h = canvas.height;
        int ragged = canvas.cells(size * .7f);
        for (int n = 0; n < count; n++) {
            // the sharpest of some places tried
            int   bx = 0, by = 0;
            float best = -1e9f;
            for (int t = 0; t < 4; t++) {
                int x = canvas.random.nextInt(canvas.texels), y = canvas.random.nextInt(canvas.texels);
                float out = 4 * h[canvas.index(x, y)] - h[canvas.index(x + reach, y)] - h[canvas.index(x - reach, y)]
                        - h[canvas.index(x, y + reach)] - h[canvas.index(x, y - reach)];
                if (out > best) {
                    best = out;
                    bx = x;
                    by = y;
                }
            }
            int   sort = n & 7;
            float r = size * canvas.range(.5f, 1.6f);
            float cx = (bx + .5f) * texel, cy = (by + .5f) * texel;
            float base = h[canvas.index(bx, by)] - deep * canvas.range(.3f, 1f);
            float tx = canvas.range(-.25f, .25f), ty = canvas.range(-.25f, .25f);
            float a = canvas.range(0, 6.28f);
            canvas.around(cx, cy, r * 1.6f, (i, dx, dy) -> {
                // five straight sides, none quite where an even shape would have it
                float d = 0;
                for (int side = 0; side < 5; side++) {
                    float turn = a + side * 1.2566f;
                    float out = dx * (float) StrictMath.cos(turn) + dy * (float) StrictMath.sin(turn);
                    d = Math.max(d, out / (r * (.7f + .6f * Noise.unit(side, (int) (a * 977), 5))));
                }
                // broken off raggedly, not sawn
                d += .7f * Noise.fbm((cx + dx) / canvas.metres, (cy + dy) / canvas.metres, ragged, ragged, 3, .65f, sort);
                if (d >= 1) return;
                float face = base + tx * dx + ty * dy;
                if (face < h[i]) h[i] = face;
            });
        }
    }
}
