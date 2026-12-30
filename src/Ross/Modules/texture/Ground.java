package Ross.Modules.texture;

/** What lies under everything: earth, sand or mud, filled in before anything is laid on it. */
public final class Ground {

    private Ground() { }

    /**
     * Earth of two colours in crumbs and clouds.
     *
     * @param crumb metres across the crumbs
     * @param high  metres that they stand
     */
    public static void earth(Painting p, int dark, int light, float crumb, float high) {
        earth(p, dark, light, crumb, high, .12f);
    }

    /** As the other {@code earth}, with clouds of light and dark about {@code broad} metres across. */
    public static void earth(Painting p, int dark, int light, float crumb, float high, float broad) {
        Cells all    = new Cells(p.cells(crumb), p.cells(crumb), p.next());
        int   clouds = p.next(), grain = p.next(), f = p.cells(broad), texels = p.texels;
        p.everywhere(all::copy, (i, u, v, cells) -> {
            cells.at(u, v);
            float own   = (cells.id >>> 9 & 255) / 255f;
            float dome  = Math.max(0, 1 - 1.6f * cells.f1 * cells.f1);
            float cloud = Noise.fbm(u, v, f, f, 4, .7f, clouds);
            float white = Noise.unit((int) (u * texels) >> 1, (int) (v * texels) >> 1, grain) - .5f;
            p.height[i] = high * (dome * (.3f + own) + .8f * cloud + .25f * white);
            p.paint(i, Painting.mix(dark, light, .5f + 1.4f * cloud + .5f * (own - .5f) + .35f * white), 1);
        });
    }

    /** Grains of single texels, lighter and darker, over whatever lies there. */
    public static void grain(Painting p, float strength, float high) {
        grain(p, strength, high, .015f);
    }

    /** As the other {@code grain}, with this share of the grains standing out dark. */
    public static void grain(Painting p, float strength, float high, float specks) {
        int seed = p.next(), dark = p.next();
        p.everywhere((i, u, v) -> {
            int   x = (int) (u * p.texels) >> 1, y = (int) (v * p.texels) >> 1;
            float white = Noise.unit(x, y, seed) - .5f;
            float k     = 1 + strength * white + (Noise.unit(x, y, dark) > 1 - specks ? -2 * strength : 0);
            p.red[i]    *= k;
            p.green[i]  *= k;
            p.blue[i]   *= k;
            p.height[i] += high * white;
        });
    }

    /**
     * Ripples left by water: rounded troughs and narrow crests that wander and fork.
     *
     * @param across whole waves across the tile, {@code up} upward: their direction and length
     */
    public static void ripples(Painting p, int across, int up, float high, float wander, int trough, int crest) {
        ripples(p, across, up, high, wander, .5f, .8f, trough, crest);
    }

    /**
     * As the other {@code ripples}.
     *
     * @param broad metres over which they bend, and a little more than those over which they swell and fade
     * @param much  how much of them there is: from about .8 they are nearly everywhere, near 0 only a crest here and there
     */
    public static void ripples(Painting p, int across, int up, float high, float wander, float broad, float much,
                               int trough, int crest) {
        Fractal warp = new Fractal(p.next(), p.cells(broad), 256, .55);
        Fractal amp  = new Fractal(p.next(), p.cells(.6f * broad), 256, .55);
        float   least = Math.min(.15f, .2f * much);
        p.everywhere((i, u, v) -> {
            float phase = across * u + up * v + wander * warp.fbm(u, v);
            float wave  = .5f - .5f * (float) Math.cos(2 * Math.PI * phase);
            float crisp = wave * wave;
            float here  = Math.max(least, much + 1.2f * amp.fbm(u, v));
            p.height[i] += high * here * crisp;
            p.paint(i, Painting.mix(trough, crest, crisp * here), .55f);
        });
    }

    /**
     * Cracks of drying mud along the borders of plates, only where the noise makes it dry.
     *
     * @param plate metres across the plates
     * @param share of the surface that has cracked
     */
    public static void cracked(Painting p, float plate, float width, float depth, float share, int inside) {
        Cells   all   = new Cells(p.cells(plate), p.cells(plate), p.next());
        Fractal bendU = new Fractal(p.next(), p.cells(.15f), 512, .6);
        Fractal bendV = new Fractal(p.next(), p.cells(.15f), 512, .6);
        Fractal dry   = new Fractal(p.next(), p.cells(.3f), 256, .55);
        float   bend  = .35f * plate / p.metres, cell = p.metres / p.cells(plate);
        p.everywhere(all::copy, (i, u, v, cells) -> {
            float wet = Noise.smooth(.25f - share, .45f - share, .5f * dry.fbm(u, v) * 2);
            if (wet <= 0) return;
            cells.at(u + bend * bendU.fbm(u, v), v + bend * bendV.fbm(u, v));
            float d    = cells.border * cell;
            float wide = width * wet * (.4f + (cells.id >>> 11 & 255) / 255f);
            // plates curl up at their rims
            p.height[i] += .4f * depth * wet * (1 - Noise.smooth(0, plate * .25f, d));
            float cut = 1 - Noise.smooth(wide * .5f, wide, d);
            p.height[i] -= depth * cut;
            p.paint(i, inside, cut);
        });
    }
}
