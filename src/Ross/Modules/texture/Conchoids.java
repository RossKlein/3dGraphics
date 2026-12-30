package Ross.Modules.texture;

import java.util.Arrays;

/**
 * Shell-shaped fracture, as flint breaks: smooth shallow bowls cut into one another. Nothing is stamped, the stone is
 * the lowest of them all at every point, so what is left of a bowl ends where it meets another, in a thin sharp ridge
 * that is never a circle. The ridges catch the light; inside a bowl faint ribs spread like ripples from the point where
 * it was struck, and fine hackles run out towards its edges.
 */
public final class Conchoids {

    private static final float TURN = (float) (2 * Math.PI);

    private final Canvas  canvas;
    private final int     n;
    /** Bends every bowl alike, so that neighbours still meet cleanly. */
    private final float[] bendX, bendY;
    /** The lowest and next lowest surface at each texel, and their slopes. */
    private final float[] low, lowX, lowY, under, underX, underY;
    /** Of the bowl that is lowest: where it was struck, and its radius. */
    private final float[] struckX, struckY, radius;
    private final int     strength, hackles;
    private final float   bendMost;

    /**
     * @param size  of the unevenness that bends the bowls, metres
     * @param stray how far it moves them, metres
     */
    public Conchoids(Canvas canvas, float size, float stray) {
        this.canvas = canvas;
        this.n      = canvas.texels;
        int all = n * n;
        bendX  = new float[all];
        bendY  = new float[all];
        low    = new float[all];
        lowX   = new float[all];
        lowY   = new float[all];
        under  = new float[all];
        underX = new float[all];
        underY = new float[all];
        struckX = new float[all];
        struckY = new float[all];
        radius  = new float[all];
        Fractal x = canvas.fractal(size, .52), y = canvas.fractal(size, .52);
        float   most = 0;
        for (int ty = 0, i = 0; ty < n; ty++) {
            for (int tx = 0; tx < n; tx++, i++) {
                bendX[i] = stray * 2 * x.fbm((tx + .5f) / n, (ty + .5f) / n);
                bendY[i] = stray * 2 * y.fbm((tx + .5f) / n, (ty + .5f) / n);
                most = Math.max(most, Math.max(Math.abs(bendX[i]), Math.abs(bendY[i])));
            }
        }
        bendMost = 1.5f * most;
        strength = canvas.next();
        hackles  = canvas.next();
    }

    /** A radius between the two, many more small than large. */
    private float between(float smallest, float largest) {
        return 1 / (float) (1 / largest + canvas.random.nextDouble() * (1 / smallest - 1 / largest));
    }

    /** Bowls all over the canvas, the large ones first. */
    public void field(int count, float largest, float smallest, float deep) {
        for (int i = 0; i < count; i++) {
            float r = between(smallest, largest);
            bowl(canvas.range(0, canvas.metres), canvas.range(0, canvas.metres), r, deep * r, 0);
        }
    }

    /** Groups of scars with sound stone between them; those of a group were struck from about the same side. */
    public void knots(int knots, int each, float largest, float smallest, float deep) {
        for (int k = 0; k < knots; k++) {
            float x = canvas.range(0, canvas.metres), y = canvas.range(0, canvas.metres);
            for (int i = 0; i < each; i++) {
                float r = between(smallest, largest);
                bowl(x + largest * (canvas.range(-.8f, .8f) + canvas.range(-.8f, .8f)),
                        y + largest * (canvas.range(-.6f, .6f) + canvas.range(-.6f, .6f)), r, deep * r, 0);
            }
        }
    }

    private void bowl(float cx, float cy, float r, float deep, float level) {
        float long_ = canvas.range(1f, 1.9f), turn = canvas.range(0, TURN);
        float cos = (float) StrictMath.cos(turn), sin = (float) StrictMath.sin(turn);
        float blow = canvas.range(0, TURN), off = r * canvas.range(.8f, 1.9f);
        float hitX = cx + off * (float) StrictMath.cos(blow), hitY = cy + off * (float) StrictMath.sin(blow);
        float k = deep / (r * r);
        canvas.around(cx, cy, r * long_ * 1.1f + bendMost, (i, dx, dy) -> {
            float x = dx + bendX[i], y = dy + bendY[i];
            float along = (x * cos + y * sin) / long_, across = y * cos - x * sin;
            float z = level - deep + k * (along * along + across * across);
            if (z >= under[i]) return;
            float gx = 2 * k * (along / long_ * cos - across * sin);
            float gy = 2 * k * (along / long_ * sin + across * cos);
            if (z < low[i]) {
                under[i]  = low[i];
                underX[i] = lowX[i];
                underY[i] = lowY[i];
                low[i]    = z;
                lowX[i]   = gx;
                lowY[i]   = gy;
                struckX[i] = hitX;
                struckY[i] = hitY;
                radius[i]  = r;
            } else {
                under[i]  = z;
                underX[i] = gx;
                underY[i] = gy;
            }
        });
    }

    /**
     * Lays the fracture into the canvas.
     *
     * @param lip   height of the thin raised line on a ridge, metres
     * @param width of that line, metres
     * @param pale  how much lighter the material of it is
     * @param ribs  steepness of the ripples, 0 for none; {@code hackle} likewise for the fine lines near the edges
     */
    public void apply(float lip, float width, float pale, float ribs, float hackle) {
        float texel = canvas.metres / n, metres = canvas.metres;
        int   cells = canvas.cells(.7f);
        for (int ty = 0, i = 0; ty < n; ty++) {
            for (int tx = 0; tx < n; tx++, i++) {
                float z = low[i];
                float r = radius[i];
                float ex = lowX[i] - underX[i], ey = lowY[i] - underY[i];
                float steep = (float) Math.sqrt(ex * ex + ey * ey);
                float ridge = steep > 1e-4f ? (under[i] - low[i]) / steep : 1e9f;
                if (ridge < width && r > 0) {
                    float u = (tx + .5f) / n, v = (ty + .5f) / n;
                    float strong = Noise.smooth(.02f, .12f, steep) * Math.max(0, Math.min(1,
                            .75f + 2.5f * Noise.fbm(u, v, cells, cells, 3, .55f, strength)));
                    float line = (1 - ridge / width) * strong;
                    z += lip * line;
                    canvas.tone[i] += pale * line;
                }
                if (r > 0) {
                    // the shortest way round the tile to the point of the blow
                    float x = (tx + .5f) * texel + bendX[i] - struckX[i];
                    float y = (ty + .5f) * texel + bendY[i] - struckY[i];
                    x -= metres * Math.round(x / metres);
                    y -= metres * Math.round(y / metres);
                    float s = (float) Math.sqrt(x * x + y * y) + 1e-4f;
                    float fade = Math.max(0, 1 - s / (3.2f * r));
                    // ripples that open out as they go
                    float waves = 9, length = 2 * (float) Math.sqrt(s * r) / waves;
                    if (length > 4 * texel) {
                        float high = ribs * length / TURN;
                        z += high * fade * fade * (float) StrictMath.sin(TURN * waves * Math.sqrt(s / r));
                    }
                    float rim = 1 - Noise.smooth(0, .3f * r, ridge);
                    if (hackle > 0 && rim > 0) {
                        int   many = Math.max(8, Math.min(512, Math.round(r / texel * 1.3f)));
                        float turn = (float) StrictMath.atan2(y, x) / TURN + .5f;
                        float line = 1 - 2.2f * Math.abs(Noise.gradient(turn, .37f, many, 1, hackles));
                        z += hackle * 4 * texel * rim * Math.max(0, line) * Math.max(0, line);
                    }
                }
                canvas.height[i] += z;
            }
        }
    }
}
