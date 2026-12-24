package Ross.Modules.texture;

/**
 * Edges of layers as they stand out of broken stone: each strong for a stretch, dying out and torn, so that no line
 * runs all the way across and no two are alike.
 */
public final class Strata {

    private Strata() { }

    /**
     * Level layers of very unequal thickness, a thick one and then a packet of thin ones, wedging out against each
     * other.
     *
     * @param thick   metres of a thick layer
     * @param high    metres that the edge of a thick layer stands out
     * @param stretch metres over which an edge lasts, about
     * @param waver   metres that an edge strays up and down
     */
    public static void lay(Canvas canvas, float thick, float high, float stretch, float waver) {
        int     n = canvas.texels;
        float   texel = canvas.metres / n;
        Fractal tear = canvas.fractal(thick * 1.2f, .66);
        int     common = canvas.next(), own = canvas.next(), runs = canvas.next();
        int     broad = canvas.cells(canvas.metres * .4f);
        float   y = 0;
        int     thin = 0;
        for (int k = 0; y < canvas.metres; k++) {
            float thickness;
            if (thin > 0) {
                thin--;
                thickness = thick * canvas.range(.1f, .3f);
            } else {
                thickness = thick * canvas.range(.55f, 2.2f);
                if (canvas.random.nextInt(2) == 0) thin = 2 + canvas.random.nextInt(4);
            }
            y += thickness;
            float strength = high * canvas.range(.3f, 1.5f) * (float) Math.sqrt(Math.min(1, thickness / thick));
            // mostly the upper layer stands out, its foot turned from a high sun
            boolean under = canvas.random.nextInt(6) == 0;
            float reach = Math.min(thickness * 1.3f, thick);
            int   cells = canvas.cells(stretch * canvas.range(.6f, 1.6f));
            int   wobble = canvas.cells(stretch * 2.5f);
            float row = (k * .3819f) % 1f;
            for (int x = 0; x < n; x++) {
                float u = (x + .5f) / n;
                float strong = strength * Noise.smooth(-.02f, .26f, Noise.fbm(u, row, cells, 64, 3, .55f, runs));
                if (strong <= 0) continue;
                float soft = y + waver * (2 * Noise.fbm(u, y / canvas.metres, broad, broad, 3, .5f, common)
                        + Noise.gradient(u, row, wobble, 64, own));
                float line = soft + thick * .25f * tear.fbm(u, y / canvas.metres);
                edge(canvas, x, line, soft, under ? -1 : 1, reach, strong, texel);
            }
        }
    }

    /**
     * One column of a step: a sharp face on the torn line, and behind it a shelf that runs out from the {@code soft}
     * one, which does not follow the tears, or each column would leave its streak. {@code side} 1 is above the line.
     */
    private static void edge(Canvas canvas, int x, float line, float soft, int side, float reach, float high,
            float texel) {
        float face = 2.2f * texel;
        int   from = Noise.floor((side < 0 ? Math.min(line, soft) - reach : line - face) / texel);
        int   to = Noise.floor((side < 0 ? line + face : Math.max(line, soft) + reach) / texel);
        for (int y = from; y <= to; y++) {
            float d = ((y + .5f) * texel - line) * side;
            float left = 1 - Math.max(0, ((y + .5f) * texel - soft) * side) / reach;
            float stands = Noise.smooth(-face, 0, d) * (left > 0 ? left * left : 0);
            canvas.height[canvas.index(x, y)] += high * stands;
        }
    }
}
