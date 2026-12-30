package Ross.Modules.texture;

/**
 * Stone that parts in layers: heights cut into steps with sharp torn edges. These edges, more than any noise, are what
 * makes a surface read as stone.
 */
public final class Steps {

    private Steps() { }

    /** Width of the face of a step, as a share of the tile: two texels of a 1024 texture. */
    private static final float EDGE = 2.2f / 1024;

    /**
     * Layers running across the canvas, one above the other, each ending below in a torn edge. A layer's height changes
     * along its length, so that its step fades and runs out.
     *
     * @param count  of layers across the tile
     * @param waver  how far the layers stray up and down, tiles
     * @param torn   how far their edges are broken, as a share of a layer
     * @param step   height between layers, metres
     * @param shelve height that a layer gains towards its lower edge, metres
     */
    public static void laminae(Canvas canvas, int count, float waver, float torn, float step, float shelve) {
        Fractal wave = canvas.fractal(canvas.metres * .45f, .45);
        Fractal tear = canvas.fractal(canvas.metres / Math.max(12, count), .62);
        int     bites = Math.max(8, count);
        Cells   bite = new Cells(bites, bites, canvas.next());
        int     uneven = Math.max(1, count / 3), along = 4 + count / 8;
        int     heights = canvas.next(), thickness = canvas.next(), runs = canvas.next();
        canvas.add((u, v) -> {
            float rough = tear.fbm(u, v);
            bite.at(u + .2f * rough / bites, v);
            float t = v + waver * wave.fbm(u, v);
            float s = count * t + .55f * Noise.gradient(.37f, t, 1, uneven, thickness)
                    + torn * (1.6f * rough + 1.2f * (bite.f1 - .5f));
            int   i = Noise.floor(s);
            float f = s - i;
            int   here = Math.floorMod(i, count), below = Math.floorMod(i - 1, count);
            float z  = step * level(u, here, along, heights, runs);
            // highest at its lower edge, which overhangs the layer below and turns away from a high sun
            float z0 = step * level(u, below, along, heights, runs);
            return z0 + (z + shelve * (1 - f) - z0) * Noise.smooth(0, count * EDGE, f);
        });
    }

    private static float level(float u, int layer, int along, int heights, int runs) {
        return 2.2f * Noise.fbm(u, (layer % 61) / 61f, along, 61, 3, .5f, heights)
                + (Noise.unit(layer, 3, runs) - .5f);
    }

    /**
     * Patches where a layer is left standing on the one under it, their outlines torn, one side a sharp step and the
     * other running out into nothing.
     *
     * @param size of the patches, metres
     * @param high of the step, metres
     * @param from the value of the noise, -1 to 1, above which there is a patch
     */
    public static void flakes(Canvas canvas, float size, float high, float from) {
        Fractal shape = canvas.fractal(size, .58);
        Fractal fade  = canvas.fractal(size * 1.3f, .5);
        Cells   bite  = new Cells(canvas.cells(size / 7), canvas.cells(size / 7), canvas.next());
        float   edge  = EDGE * canvas.metres / size * 1.3f;
        canvas.add((u, v) -> {
            float n = shape.fbm(u, v);
            bite.at(u, v);
            n += .045f * (bite.f1 - .5f);
            float runs = Noise.smooth(-.12f, .22f, fade.fbm(u, v));
            return high * runs * Noise.smooth(from, from + edge, n);
        });
    }

    /**
     * Steps whose edges run in a chain of small curves, as a cleaved stone breaks: broad smooth plates lying one on
     * another.
     *
     * @param size of the plates, metres
     * @param high of the step, metres
     * @param from the value of the noise, -1 to 1, above which there is a plate
     */
    public static void scallops(Canvas canvas, float size, float high, float from) {
        Fractal shape = canvas.fractal(size, .42);
        Fractal fade  = canvas.fractal(size * 1.3f, .5);
        Cells   bite  = new Cells(canvas.cells(size / 9), canvas.cells(size / 9), canvas.next());
        float   edge  = EDGE * canvas.metres / size * 1.3f;
        canvas.add((u, v) -> {
            bite.at(u, v);
            float n = shape.fbm(u, v) + .11f * (bite.f1 - .5f);
            float runs = Noise.smooth(-.2f, .15f, fade.fbm(u, v));
            // the plate lifts a little towards its edge
            float lift = 1 - .5f * Noise.smooth(from, from + .25f, n);
            return high * runs * lift * Noise.smooth(from, from + edge, n);
        });
    }

    /**
     * Terraces on a fractal height, at three scales one inside the other, each with a ragged fractal edge: steps of
     * steps, as where a bedded stone has spalled again and again.
     *
     * @param size of the largest, metres
     * @param high of its steps, metres
     */
    public static void nested(Canvas canvas, float size, float high) {
        float scale = size, step = high;
        for (int k = 0; k < 3; k++, scale *= .42f, step *= .55f) {
            Fractal ground = canvas.fractal(scale, .5);
            Fractal ragged = canvas.fractal(scale / 5, .62);
            Fractal fade   = canvas.fractal(scale * 1.5f, .5);
            float   z = step, width = EDGE * canvas.metres / scale * 4;
            canvas.add((u, v) -> {
                float q = 2.6f * ground.fbm(u, v) + .18f * ragged.fbm(u, v);
                int   i = Noise.floor(q);
                float cut = i + Noise.smooth(0, width, q - i);
                float runs = Noise.smooth(-.2f, .15f, fade.fbm(u, v));
                return z * (runs * cut + (1 - runs) * (q - .5f));
            });
        }
    }
}
