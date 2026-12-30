package Ross.Modules.tree;

import Ross.Modules.texture.Cells;
import Ross.Modules.texture.Fractal;
import Ross.Modules.texture.Ground;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Strokes;

import java.util.function.Consumer;

import static Ross.Modules.texture.Noise.smooth;

/**
 * The barks to choose from. Each is painted on a square of {@link #METRES} that repeats, upward in the texture being up
 * the trunk, with heights in metres and colours without any shading. The square is large so that a trunk hardly shows the
 * same spot twice: numbers of things are given for {@link #COUNTED} metres of it, and there are as many more as it is larger.
 */
public enum Bark {
    /** Long ragged ridges that meet and part, flaking crosswise, with specks of lichen. */
    CEDAR(1, "Ridged cedar", Bark::cedar),
    /** Smooth, with upright streaks of lime, orange and wine where strips have come off. */
    RAINBOW(2, "Rainbow eucalyptus", Bark::rainbow),
    /** Deep and shredded into fibres and hanging strips. */
    STRINGY(3, "Stringy bark", Bark::stringy),
    /** The foot of a great buttress: nearly smooth, wrinkled, stained and scarred. */
    BUTTRESS(4, "Buttress giant", Bark::buttress),
    /** Smooth, where flakes large and small have fallen at different times. */
    PATCHWORK(8, "Patchwork", Bark::patchwork),
    /** Rings left by fallen fronds. */
    PALM(9, "Ringed palm", Bark::palm),
    /** The stubs of old fronds, some broken off and some gone. */
    FROND_STUBS(10, "Palm stubs", Bark::stubs),
    /** Satin copper that peels in broad sheets, olive below. */
    PEELING(12, "Peeling copper", Bark::peeling),
    /** Smooth, green and golden, with a pale ring wherever a leaf was. */
    CANE(13, "Golden cane", Bark::cane);

    /** Metres across the square. */
    public static final float METRES = 4f;
    /** Metres across the part of it that has as many ridges, plates, pores as the numbers below say. */
    private static final float COUNTED = 2f;

    public final int    number;
    public final String title;
    private final Consumer<Painting> painter;

    Bark(int number, String title, Consumer<Painting> painter) {
        this.number  = number;
        this.title   = title;
        this.painter = painter;
    }

    /** @param p of {@link #METRES} */
    public void paint(Painting p) {
        painter.accept(p);
        // weather: broad drifts of light and dark, warm and cold, that no two parts of a trunk share
        Fractal light = new Fractal(p.next(), p.cells(1.6f), p.texels / 32, .55), warm = new Fractal(p.next(), p.cells(1.1f), p.texels / 32, .5);
        p.everywhere((i, u, v) -> {
            float k = 1 + .26f * light.fbm(u, v), w = .10f * warm.fbm(u, v);
            p.red[i]   = Math.min(255, p.red[i] * k * (1 + w));
            p.green[i] = Math.min(255, p.green[i] * k);
            p.blue[i]  = Math.min(255, p.blue[i] * k * (1 - w));
        });
    }

    // ---- The barks --------------------------------------------------------

    private static void cedar(Painting p) {
        Fractal sway = new Fractal(p.next(), p.cells(.45f), p.texels, .5), ragged = new Fractal(p.next(), p.cells(.05f), p.texels, .7);
        Fractal wx = new Fractal(p.next(), p.cells(.05f), p.texels, .6), wy = new Fractal(p.next(), p.cells(.05f), p.texels, .6);
        Fractal cloud = new Fractal(p.next(), p.cells(.35f), p.texels, .55);
        Fibre   streak = fibre(p, .30f, 9), grain = fibre(p, .08f, 8);
        int     across = 27, up = 3;
        Cells   allRuns = cells(p, across, up), allFlakes = cells(p, 48, 34);
        p.everywhere(() -> new Cells[] {allRuns.copy(), allFlakes.copy()}, (i, u, v, cells) -> {
            Cells runs = cells[0], flakes = cells[1];
            float g = ragged.fbm(u, v), a = u + (.040f * sway.fbm(u, v) + .015f * g) / p.metres;
            runs.at(a, v);
            float own = unit(runs.id, 3), d = apart(runs, across, up), open = .013f * (.5f + own) * beside(runs, across, up);
            float body = smooth(.05f * open, open, d + .004f * g), top = Math.min(1, d / .030f);
            flakes.at(u + .024f * wx.fbm(u, v) / p.metres, v + .024f * wy.fbm(u, v) / p.metres);
            float flake = unit(flakes.id, 4), f = grain.fbm(u, v), s = streak.fbm(u, v);
            // only the lower edges of flakes stand off, and not everywhere
            float edge = (1 - smooth(.0005f, .0050f, apart(flakes, 48, 34))) * smooth(-.10f, .30f, flakes.nextY - flakes.fromY)
                    * smooth(-.25f, .05f, wx.fbm(v, u));
            p.height[i] = body * (.018f + .016f * (float) Math.sqrt(top) + .008f * own + .0050f * flake - .0050f * flakes.fromY
                    - .005f * edge) + .0055f * g + .002f * f;
            int colour = Painting.mix(0x745548, 0xBCA898, .42f + .28f * (flake - .5f) + 1.1f * s + .5f * f + .25f * top - .1f);
            colour = Painting.mix(colour, 0x8A5A46, .45f * smooth(.02f, .35f, cloud.fbm(u, v)));
            colour = Painting.mix(colour, 0x3A251D, .75f * edge);
            colour = Painting.mix(Painting.mix(0x24150F, 0x6A4030, smooth(0, .7f, body)), colour, smooth(.35f, 1f, body));
            p.paint(i, light(colour, .55f * g), 1);
        });
        lichen(p, 150, .005f, .018f, .6f, 0x86AE92, 0x78A088, 0xA0BCA0);
        Ground.grain(p, .10f, .0006f, 0);
    }

    private static void rainbow(Painting p) {
        Fractal broad = new Fractal(p.next(), p.cells(.7f), p.texels, .5);
        Fractal hue   = new Fractal(p.next(), p.cells(.45f), p.texels, .5);
        Fibre   fine  = fibre(p, .25f, 8);
        p.everywhere((i, u, v) -> {
            float b = broad.fbm(u, v), h = hue.fbm(u, v), f = fine.fbm(u, v);
            int   c = Painting.mix(0x8D7E74, 0xA79A8C, .5f + 1.3f * b);
            c = Painting.mix(c, 0x8A8C62, smooth(.05f, .55f, h) * .7f);
            c = Painting.mix(c, 0x8A7078, smooth(.10f, .60f, -h) * .45f);
            p.height[i] = .006f * b + .0010f * f;
            p.paint(i, light(c, .16f * f), 1);
        });
        Fractal where = new Fractal(p.next(), p.cells(.5f), p.texels, .5);
        // the oldest scars are wide and dull, the newest narrow and bright
        p.scatter(many(p, 110), (x, y) -> strip(p, x, y, p.range(.25f, .75f), p.range(.020f, .055f), .0012f, .5f,
                p.vary(p.pick(0x84904E, 0x9C6E54, 0x74807C, 0x86606A), .1f, .05f)));
        p.scatter(many(p, 900), (x, y) -> {
            float here = where.fbm(x / p.metres, y / p.metres);
            if (p.range(-.5f, .5f) > 1.6f * here + .15f) return;
            strip(p, x, y, p.range(.05f, .24f), p.range(.007f, .022f), .0016f, .9f,
                    p.vary(here > .05f ? p.pick(0x9DB03A, 0xB4C24A, 0x7E9C3A, 0xA8B858)
                                       : p.pick(0x9DB03A, 0xC4642C, 0xD07A38, 0x8E3A34), .1f, .05f));
        });
        p.scatter(many(p, 70), (x, y) -> strip(p, x, y, p.range(.15f, .5f), p.range(.004f, .012f), .0018f, .95f,
                p.vary(p.pick(0xCE5A24, 0xD8803C, 0x9A2E2C, 0x4E7C5C), .1f, .05f)));
        Ground.grain(p, .05f, .0002f, 0);
    }

    private static void stringy(Painting p) {
        ridges(p, new Ridges(17, 2, .05f, .010f, .030f, .034f, .4f, .0008f, .001f),
                0x1E120D, 0x5C3A29, 0x9A7A62, 0x7E4028);
        Fibre   thread = fibre(p, .30f, 24), rope = fibre(p, .5f, 9);
        p.everywhere((i, u, v) -> {
            float t = thread.ridged(u, v), r = rope.fbm(u, v);
            p.height[i] += .006f * t + .008f * r;
            tone(p, i, .55f * (t - .45f) + .35f * r);
        });
        p.scatter(many(p, 420), (x, y) -> {
            float length = p.range(.18f, .8f), lift = p.heightAt(x, y) + p.range(.002f, .009f);
            int   colour = p.vary(p.pick(0x8A6248, 0xA68468, 0x6E4630, 0xB49A82), .14f, .04f);
            Strokes.blade(p, x, y, (float) Math.PI / 2 + p.range(-.07f, .07f), length, p.range(.003f, .016f),
                    p.range(-.2f, .2f), lift, lift - .006f, .004f, -.002f, .8f, colour, p.vary(colour, .15f, .02f));
        });
        Ground.grain(p, .14f, .0008f, 0);
    }

    private static void buttress(Painting p) {
        Fractal lumps = new Fractal(p.next(), p.cells(.6f), p.texels, .5);
        Fractal cloud = new Fractal(p.next(), p.cells(.35f), p.texels, .62);
        Fractal pale  = new Fractal(p.next(), p.cells(.28f), p.texels, .66);
        Fractal skin = new Fractal(p.next(), p.cells(.03f), p.texels, .7);
        Fibre   wrinkle = fibre(p, .16f, 6), runs = fibre(p, 1f, 9);
        p.everywhere((i, u, v) -> {
            float l = lumps.fbm(u, v), c = cloud.fbm(u, v), w = wrinkle.ridged(u + .02f * l / p.metres, v), s = skin.fbm(u, v);
            p.height[i] = .030f * l + .0028f * w + .0022f * s;
            int colour = Painting.mix(0x6A5349, 0x9C8576, .5f + 1.1f * c + .35f * (w - .5f));
            colour = Painting.mix(colour, 0xB9AC9E, .7f * smooth(.08f, .34f, pale.fbm(u, v)));
            colour = Painting.mix(colour, 0x46342E, .65f * smooth(.10f, .42f, runs.fbm(u, v)));
            p.paint(i, light(colour, .24f * s + .18f * (w - .5f)), 1);
        });
        // where bark has flaked off, a little below the rest
        p.scatter(many(p, 60), (x, y) -> strip(p, x, y, p.range(.05f, .22f), p.range(.015f, .045f), .0035f, .7f,
                p.vary(p.pick(0x7C5442, 0x8E6852, 0x5E443A), .1f, .03f)));
        p.scatter(many(p, 26), (x, y) -> strip(p, x, y, p.range(.25f, .8f), p.range(.003f, .007f), .008f, .9f, 0x2E211D));
        pores(p, 1500, .003f, .011f, .0014f, 0xAE9C8A, 0x4C3A32);
        lichen(p, 60, .012f, .05f, .5f, 0xC4C2B2, 0xA6AE98);
        Ground.grain(p, .10f, .0005f, 0);
    }

    private static void patchwork(Painting p) {
        Fractal cloud = new Fractal(p.next(), p.cells(.25f), p.texels, .6), skin = new Fractal(p.next(), p.cells(.02f), p.texels, .65);
        Fractal lumps = new Fractal(p.next(), p.cells(.6f), p.texels, .5);
        Fibre   stain = fibre(p, .7f, 5);
        p.everywhere((i, u, v) -> {
            p.height[i] = .012f * lumps.fbm(u, v);
            p.paint(i, Painting.mix(0xD0C0A6, 0xB8A68C, .5f + 1.6f * cloud.fbm(u, v)), 1);
        });
        // what is left of older and older skins, from broad sheets down to crumbs
        int[]   skins = {0xA79A88, 0xB49A80, 0x93887A, 0xA5886E, 0x82766A};
        float[] broad = {.60f, .42f, .34f, .20f, .12f}, from = {-.06f, .07f, .10f, .17f, .22f};
        for (int layer = 0; layer < skins.length; layer++) {
            Fractal shape = new Fractal(p.next(), p.cells(broad[layer]), p.texels, .40), rag = new Fractal(p.next(), p.cells(.05f), p.texels, .5);
            int     k = layer;
            p.everywhere((i, u, v) -> {
                float in = shape.fbm(u, v) + .022f * rag.fbm(u, v) - from[k];
                if (in <= 0) return;
                float on = smooth(0, .010f, in), rim = 1 - smooth(0, .030f, in);
                p.height[i] += .0024f * on + .0012f * rim;
                p.paint(i, light(Painting.mix(skins[k], 0x584C3E, .35f * rim), .7f * cloud.fbm(v, u)), .92f * on);
            });
        }
        // fresh scars, pale or rusty
        p.scatter(many(p, 46), (x, y) -> strip(p, x, y, p.range(.05f, .22f), p.range(.02f, .06f), .0022f, .85f,
                p.vary(p.pick(0xD6C9A4, 0xCBB98C, 0xB08258), .06f, .02f)));
        p.everywhere((i, u, v) -> {
            float s = skin.fbm(u, v);
            p.height[i] += .0010f * s;
            tone(p, i, .15f * s - .30f * smooth(.08f, .4f, stain.fbm(u, v)));
        });
        pores(p, 900, .003f, .009f, .0010f, 0xB9B090, 0x5E584A);
        Ground.grain(p, .06f, .0003f, 0);
    }

    private static void palm(Painting p) {
        Fractal sway = new Fractal(p.next(), p.cells(.5f), p.texels, .5), cloud = new Fractal(p.next(), p.cells(.3f), p.texels, .6);
        Fractal skin = new Fractal(p.next(), p.cells(.02f), p.texels, .7);
        Fibre   grain = fibre(p, .09f, 7), split = fibre(p, .22f, 10);
        int     rings = whole(p, 19), waves = whole(p, 3), seed = p.next();
        p.everywhere((i, u, v) -> {
            // rings are not all as far apart
            float at  = rings * v + .32f * sway.fbm(u, v) + .28f * (float) Math.sin(2 * Math.PI * waves * v);
            int   n   = Noise.floor(at);
            float f   = at - n, own = Noise.unit(Math.floorMod(n, rings), 0, seed);
            float scar = 1 - smooth(.03f, .20f + .08f * own, f), lip = smooth(.80f, .99f, f);
            float g = grain.fbm(u, v), s = skin.fbm(u, v);
            float crack = smooth(.62f, .80f, split.ridged(u, v)) * (1 - scar);
            p.height[i] = .008f * f + .007f * lip - .003f * scar - .007f * crack + .0028f * g + .0012f * s;
            int colour = Painting.mix(0x85796A, 0xB9AB96, .5f + .4f * (own - .5f) + .9f * cloud.fbm(u, v) + .5f * g);
            colour = Painting.mix(colour, 0x6A4F3A, .75f * scar);
            colour = Painting.mix(colour, 0x3A2C22, .8f * crack + .55f * (1 - smooth(0, .05f, f)));
            p.paint(i, light(colour, .25f * s), 1);
        });
        lichen(p, 70, .01f, .05f, .55f, 0xC8C8B8, 0x92A07E);
        Ground.grain(p, .10f, .0006f, 0);
    }

    private static void stubs(Painting p) {
        int     cols = whole(p, 8), rows = whole(p, 7), seed = p.next();
        Fractal wx = new Fractal(p.next(), p.cells(.45f), p.texels, .5), wy = new Fractal(p.next(), p.cells(.45f), p.texels, .5);
        Fractal cloud = new Fractal(p.next(), p.cells(.08f), p.texels, .65), rot = new Fractal(p.next(), p.cells(.5f), p.texels, .5);
        Fibre   grain = fibre(p, .12f, 12), hair = fibre(p, .1f, 20);
        p.everywhere((i, u, v) -> {
            float bent = u + .13f * wx.fbm(u, v) / p.metres, high = v + .13f * wy.fbm(u, v) / p.metres;
            float a = cols * bent + rows * high, b = cols * bent - rows * high;
            int   ia = Noise.floor(a), ib = Noise.floor(b);
            float fa = a - ia, fb = b - ib;
            int   id = Noise.hash(Math.floorMod(ia + ib, 2 * cols), Math.floorMod(ia - ib, 2 * rows), seed);
            float own = unit(id, 1), kind = unit(id, 2), slant = unit(id, 3) - .5f, d = Math.min(Math.min(fa, 1 - fa), Math.min(fb, 1 - fb));
            float c = cloud.fbm(u, v), g = grain.fbm(u, v), h = hair.ridged(u, v), r = rot.fbm(u, v);
            // up the stub and across it, each -1 to 1
            float up = fa - fb, side = fa + fb - 1;
            boolean gone = kind + .8f * r < .14f;
            // broken off at a height of its own, aslant and splintered
            float end  = .95f - 1.15f * own * own + .9f * slant * side + .55f * g + .25f * c;
            float left = 1 - smooth(-.05f, .07f, up - end);
            float body = gone ? 0 : smooth(.01f, .10f + .08f * unit(id, 4), d + .08f * c - .06f * unit(id, 5));
            float stub = body * left;
            p.height[i] = stub * (.028f + .040f * (up + 1) / 2 + .026f * unit(id, 6) - .018f * side * side + .003f * g)
                    + body * (1 - left) * .016f + .008f * h * (1 - stub);
            int gap    = Painting.mix(0x281A11, 0x7A5636, h);
            int colour = Painting.mix(0x5F4B38, 0xA8947A, .5f + 1.0f * (unit(id, 7) - .5f) + .8f * c + .5f * g);
            colour = Painting.mix(colour, 0x6F7550, .5f * smooth(.05f, .35f, r + .3f * c));
            // the torn end shows fresh wood
            colour = Painting.mix(colour, Painting.mix(0xB89C74, 0x7A5836, h), .75f * smooth(-.24f, -.04f, up - end));
            int below = Painting.mix(0x4A3424, 0x8E6C48, .8f * h + .3f * c);
            p.paint(i, Painting.mix(gap, Painting.mix(below, colour, left), body), 1);
        });
        // mats of old fibre, thick in some places and missing in others
        p.scatter(many(p, 1500), (x, y) -> {
            if (rot.fbm(y / p.metres, x / p.metres) < p.range(-.05f, .30f)) return;
            float lift = p.heightAt(x, y) + p.range(.001f, .008f);
            int   colour = p.vary(p.pick(0x8A6440, 0x5C4028, 0xA88458), .15f, .03f);
            Strokes.blade(p, x, y, (float) Math.PI / 2 + p.range(-.7f, .7f), p.range(.06f, .26f), .0035f, p.range(-1f, 1f),
                    lift, lift, .004f, 0, .3f, colour, colour);
        });
        Ground.grain(p, .12f, .0008f, 0);
    }

    private static void cane(Painting p) {
        Fractal hue = new Fractal(p.next(), p.cells(.7f), p.texels, .5), sway = new Fractal(p.next(), p.cells(.6f), p.texels, .5);
        Fibre   grain = fibre(p, .3f, 14);
        int     rings = whole(p, 7), seed = p.next();
        p.everywhere((i, u, v) -> {
            float at = rings * v + .10f * sway.fbm(u, v), f = at - Noise.floor(at), own = Noise.unit(Math.floorMod(Noise.floor(at), rings), 0, seed);
            float ring = 1 - smooth(.03f, .07f, Math.min(f, 1 - f)), g = grain.fbm(u, v);
            // young wood below a ring is waxy and pale, and yellows further down
            int   c = Painting.mix(0x7F9A3E, 0xD9B44A, .30f + .55f * own + 1.1f * hue.fbm(u, v) + .25f * (1 - f));
            c = Painting.mix(c, 0xDCD9B0, .45f * smooth(.72f, .93f, f));
            c = Painting.mix(c, 0x9C8E62, .85f * ring);
            p.height[i] = .004f * ring + .0007f * g;
            p.paint(i, light(c, .16f * g), 1);
        });
        Ground.grain(p, .05f, .0002f, 0);
    }

    private static void peeling(Painting p) {
        Fractal lumps = new Fractal(p.next(), p.cells(.6f), p.texels, .5), cloud = new Fractal(p.next(), p.cells(.3f), p.texels, .55);
        Fibre   lines = band(p, .4f, 8), runs = fibre(p, .4f, 8);
        Fractal skin = new Fractal(p.next(), p.cells(.02f), p.texels, .65);
        p.everywhere((i, u, v) -> {
            float c = cloud.fbm(u, v), l = lines.fbm(u, v);
            p.height[i] = .016f * lumps.fbm(u, v) + .0006f * l + .0005f * skin.fbm(u, v);
            p.paint(i, light(Painting.mix(0x76774E, 0x9A8E5C, .5f + 1.3f * c), .25f * l), 1);
        });
        // broad sheets with clean torn edges, the outer ones paler and more worn
        for (int layer = 0; layer < 3; layer++) {
            Fibre   sheet = new Fibre(p.next(), whole(p, 2), whole(p, 6), 3);
            Fractal rag = new Fractal(p.next(), p.cells(.05f), p.texels, .5);
            int     k = layer, dark = new int[] {0x86472F, 0x9A5A3C, 0xB88462}[k], bright = new int[] {0xA8633F, 0xB97A52, 0xD6B08C}[k];
            float   from = new float[] {-.20f, .02f, .20f}[k];
            p.everywhere((i, u, v) -> {
                float in = sheet.fbm(u + .10f * rag.fbm(v, u) / p.metres, v) + .018f * rag.fbm(u, v) - from;
                if (in <= 0) return;
                float c = cloud.fbm(v, u), l = runs.fbm(u + .37f * k, v), edge = 1 - smooth(0, .055f, in);
                // it curls up along the tear and is thin enough there to be pale
                p.height[i] += .0016f + .0085f * edge * edge;
                p.paint(i, light(Painting.mix(Painting.mix(dark, bright, .5f + 1.3f * c), 0xE2C2A0, .6f * edge * edge), .22f * l), 1);
            });
        }
        // rolls of loose skin, hanging by one end
        p.scatter(many(p, 34), (x, y) -> {
            float lift = p.heightAt(x, y) + .004f, wide = p.range(.012f, .034f);
            int   colour = p.vary(p.pick(0xC98E64, 0xB97650, 0xD8AC84), .07f, .02f);
            Strokes.blade(p, x, y, p.range(-.5f, .15f) + (p.chance(.5) ? (float) Math.PI : 0), p.range(.07f, .22f),
                    wide, p.range(-.7f, .7f), lift, lift + .016f, .004f, .007f, .6f, colour, p.vary(colour, .10f, .02f));
        });
        pores(p, 900, .005f, .018f, .0008f, 0xB88460, 0x6E3A24);
        Ground.grain(p, .05f, .0003f, 0);
    }

    // ---- What they share --------------------------------------------------

    /**
     * @param across ridges across the tile, {@code up} up it: how long they run before they fork
     * @param wander metres that they stray to the side
     * @param open   metres across a furrow
     * @param deep   metres from its floor to the shoulder of a ridge, {@code round} more to its middle
     * @param scale  metres up a ridge from one crack to the next
     * @param crack  metres across a crack
     * @param lift   metres that a scale stands out more at its foot than at its head
     */
    private record Ridges(int across, int up, float wander, float open, float deep, float round, float scale, float crack,
                          float lift) { }

    private static void ridges(Painting p, Ridges r, int furrow, int dark, int bright, int inner) {
        Fractal sway = new Fractal(p.next(), p.cells(.45f), p.texels, .5), ragged = new Fractal(p.next(), p.cells(.05f), p.texels, .65);
        Fractal cloud = new Fractal(p.next(), p.cells(.4f), p.texels, .5);
        Fibre   grain = fibre(p, .10f, 7);
        Fractal wobble = new Fractal(p.next(), p.cells(.07f), p.texels, .55), slow = new Fractal(p.next(), p.cells(Math.max(.12f, 2 * r.scale)), p.texels, .5);
        Fractal whole = new Fractal(p.next(), p.cells(.09f), p.texels, .5);
        Cells   all  = cells(p, r.across, r.up);
        int     rows = p.cells(r.scale);
        float   wide = COUNTED / r.across, tall = p.metres / rows;
        p.everywhere(all::copy, (i, u, v, runs) -> {
            float g = ragged.fbm(u, v), f = grain.fbm(u, v);
            float a = u + (r.wander * sway.fbm(u, v) + .009f * g) / p.metres;
            runs.at(a, v);
            float own  = unit(runs.id, 3), d = apart(runs, r.across, r.up);
            // wide between two ridges side by side, a mere crack where one ends above another
            float open = r.open * (.55f + .9f * own) * beside(runs, r.across, r.up);
            float body = smooth(.12f * open, open, d);
            float dome = Math.min(1, d / (.42f * wide));
            // each ridge has cracks of its own, straight across it, and not all of them go all the way
            float at    = rows * (v + unit(runs.id, 6)) + .55f * wobble.fbm(u, v) + 1.1f * slow.fbm(u, v);
            int   row   = Noise.floor(at);
            float f1    = at - row, flake = Noise.unit(runs.id, Math.floorMod(row, rows), 9);
            float line  = Math.min(f1, 1 - f1) * tall;
            float cut   = (1 - smooth(.3f * r.crack, 1.8f * r.crack, line + .0010f * g)) * smooth(-.20f, .02f, whole.fbm(u, v));
            p.height[i] = body * (r.deep + r.round * (float) Math.sqrt(dome) * .5f + .30f * r.round * own
                    + r.lift * (flake + .8f * (.5f - f1)) - .9f * r.lift * cut) + .003f * g + .0025f * f;
            int colour = Painting.mix(dark, bright, .10f + .45f * flake + .40f * dome + .6f * f + .7f * cloud.fbm(u, v));
            if (flake > .82f) colour = Painting.mix(colour, inner, .55f);
            colour = Painting.mix(colour, furrow, .75f * cut);
            // the sides of a ridge show the inner bark
            colour = Painting.mix(Painting.mix(furrow, inner, .55f * body), colour, smooth(.45f, 1f, body));
            p.paint(i, light(colour, .35f * g), 1);
        });
    }

    /** Of {@code count} things across {@link #COUNTED} metres, those across the tile. */
    private static int whole(Painting p, int count) { return Math.round(count * p.metres / COUNTED); }

    /** Of {@code count} things scattered over {@link #COUNTED} metres square, those on the tile. */
    private static int many(Painting p, int count) { return Math.round(count * p.metres * p.metres / (COUNTED * COUNTED)); }

    private static Cells cells(Painting p, int across, int up) { return new Cells(whole(p, across), whole(p, up), p.next()); }

    /** Metres from the last point asked about to the border of its cell, of {@code across} by {@code up} cells. */
    private static float apart(Cells cells, int across, int up) {
        float x = cells.fromX - cells.nextX, y = cells.fromY - cells.nextY, length = (float) Math.sqrt(x * x + y * y);
        if (length < 1e-6f) return 0;
        x *= across / length;
        y *= up / length;
        return cells.border * COUNTED / (float) Math.sqrt(x * x + y * y);
    }

    /** 1 where the nearest cells stand side by side, and little where one stands above the other. */
    private static float beside(Cells cells, int across, int up) {
        float x = Math.abs(cells.fromX - cells.nextX) / across, y = Math.abs(cells.fromY - cells.nextY) / up;
        return .12f + .88f * smooth(.35f, .95f, x / Math.max(1e-9f, (float) Math.sqrt(x * x + y * y)));
    }

    /** Noise drawn out one way, which unlike a {@link Fractal} asked at a multiple repeats only with the tile. */
    private record Fibre(int seed, int fx, int fy, int octaves) {

        /** About -1 to 1. */
        float fbm(float u, float v) { return Noise.fbm(u, v, fx, fy, octaves, .6f, seed); }

        /** 0 to about 1, with sharp crests. */
        float ridged(float u, float v) {
            float sum = 0, strength = 1, total = 0;
            for (int i = 0, x = fx, y = fy; i < octaves; i++, x *= 2, y *= 2, strength *= .6f) {
                float n = 1 - Math.abs(Noise.gradient(u, v, x, y, seed + i));
                sum   += strength * n * n;
                total += strength;
            }
            return sum / total;
        }
    }

    /** Drawn out up the trunk, {@code stretch} times as long as wide. */
    private static Fibre fibre(Painting p, float length, int stretch) { return drawn(p, p.cells(length) * stretch, p.cells(length)); }

    /** Drawn out round the trunk. */
    private static Fibre band(Painting p, float length, int stretch) { return drawn(p, p.cells(length), p.cells(length) * stretch); }

    private static Fibre drawn(Painting p, int fx, int fy) {
        int octaves = 1;
        while (Math.max(fx, fy) << octaves <= p.texels / 3) octaves++;
        return new Fibre(p.next(), fx, fy, octaves);
    }

    /** An upright lens with an uneven edge, {@code deep} below what is round it. */
    private static void strip(Painting p, float x, float y, float length, float width, float deep, float share, int colour) {
        int   wave = p.next(), other = p.vary(colour, .18f, .05f);
        float texel = p.texel(), lean = p.range(-.04f, .04f), blunt = p.range(.45f, .9f);
        int   tall = Math.max(2, (int) (length / texel)), half = Math.max(2, (int) (.8f * width / texel));
        int   x0 = Noise.floor(x / texel), y0 = Noise.floor((y - length / 2) / texel);
        for (int ty = 0; ty < tall; ty++) {
            float s = (ty + .5f) / tall;
            float w = .5f * width * (float) Math.pow(Math.sin(Math.PI * s), blunt);
            float mid = lean * (s - .5f) * length + .25f * width * Noise.gradient(s, .1f, 3, 1, wave);
            float left = w * (1 + .35f * Noise.gradient(s, .3f, 7, 1, wave + 1));
            float right = w * (1 + .35f * Noise.gradient(s, .6f, 7, 1, wave + 2));
            for (int tx = -half; tx <= half; tx++) {
                float dx = tx * texel - mid, in = (dx < 0 ? left + dx : right - dx);
                if (in <= 0) continue;
                int   i = p.index(x0 + tx, y0 + ty);
                float on = smooth(0, 2.5f * texel, in);
                p.height[i] -= deep * smooth(0, .004f, in);
                p.paint(i, Painting.mix(colour, other, s), share * on);
            }
        }
    }

    /** Small pores drawn out across the trunk: a raised rim and a dark middle. */
    private static void pores(Painting p, int count, float small, float large, float high, int rim, int middle) {
        p.scatter(many(p, count), (x, y) -> {
            float half = p.range(small, large) / 2, flat = Math.max(half * p.range(.25f, .5f), 1.5f * p.texel());
            float much = p.range(.35f, .9f);
            p.around(x, y, half, (i, dx, dy) -> {
                float d = (float) Math.sqrt(dx * dx / (half * half) + dy * dy / (flat * flat));
                if (d > 1) return;
                p.height[i] += high * (1 - d * d) - 1.4f * high * (1 - smooth(0, .5f, d));
                p.paint(i, d < .4f ? middle : rim, much * (1 - smooth(.7f, 1f, d)));
            });
        });
    }

    /** Crusts of lichen, in clusters and ragged at their edge. */
    private static void lichen(Painting p, int count, float small, float large, float share, int... colours) {
        Fractal where = new Fractal(p.next(), p.cells(.4f), p.texels, .5);
        int     f = p.cells(.012f);
        p.scatter(many(p, count * 2), (x, y) -> {
            if (where.fbm(x / p.metres, y / p.metres) < p.range(-.15f, .25f)) return;
            float radius = p.range(small, large) * p.range(.5f, 1f);
            int   colour = p.vary(p.pick(colours), .08f, .04f), edge = p.next();
            p.around(x, y, radius * 1.4f, (i, dx, dy) -> {
                float n  = Noise.fbm((i % p.texels) / (float) p.texels, (i / p.texels) / (float) p.texels, f, f, 4, .7f, edge);
                float in = 1 + .9f * n - (float) Math.sqrt(dx * dx + dy * dy) / radius;
                if (in <= 0) return;
                float on = smooth(0, .25f, in);
                p.height[i] += .0012f * on * (1 + n);
                p.paint(i, light(colour, .5f * n), share * on);
            });
        });
    }

    private static float unit(int id, int use) { return Noise.unit(id, use, 77); }

    private static int light(int c, float more) {
        float k = 1 + more;
        return Painting.rgb((c >> 16 & 255) * k, (c >> 8 & 255) * k, (c & 255) * k);
    }

    private static void tone(Painting p, int i, float more) {
        float k = Math.max(.2f, 1 + more);
        p.red[i]   = Math.min(255, p.red[i] * k);
        p.green[i] = Math.min(255, p.green[i] * k);
        p.blue[i]  = Math.min(255, p.blue[i] * k);
    }
}
