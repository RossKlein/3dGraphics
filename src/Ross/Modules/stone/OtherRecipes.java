package Ross.Modules.stone;

import Ross.Modules.texture.Canvas;
import Ross.Modules.texture.Cells;
import Ross.Modules.texture.Cracks;
import Ross.Modules.texture.Fractal;
import Ross.Modules.texture.Grain;
import Ross.Modules.texture.Marks;
import Ross.Modules.texture.Noise;

/** Stones that are none of the four: basalt and granite. */
final class OtherRecipes {

    private OtherRecipes() { }

    static final StoneRecipe BASALT = new StoneRecipe("Columnar basalt", false, true, true,
            OtherRecipes::dense, null,
            canvas -> {
                columns(canvas);
                Surfaces.clouds(canvas, .14f);
            });

    static final StoneRecipe GRANITE = new StoneRecipe("Weathered granite", false, false, false, canvas -> {
        Surfaces.lumps(canvas, .18f, .006f);
        // crystals that weather at different rates: each stands or sinks, and leans its own way
        Cells   crystal = new Cells(canvas.cells(.014f), canvas.cells(.014f), canvas.next());
        Fractal wx = canvas.fractal(.03f, .6), wy = canvas.fractal(.03f, .6);
        float   cell = canvas.metres / canvas.cells(.014f);
        Fractal patch = canvas.fractal(.35f, .5);
        float[] tone = { -.45f, .05f, .28f };
        float[] mica = new float[canvas.tone.length];
        int[]   at = { 0 };
        canvas.add((u, v) -> {
            crystal.at(u + .007f * wx.fbm(u, v), v + .007f * wy.fbm(u, v));
            int id = crystal.id;
            int kind = (id & 7) == 0 ? 0 : (id & 7) < 5 ? 1 : 2;
            mica[at[0]++] = tone[kind] + ((id >>> 8 & 255) / 255f - .5f) * .1f;
            float inside = Noise.smooth(0, .12f, crystal.border);
            float lean = ((id >>> 16 & 255) / 255f - .5f) * crystal.fromX
                       + ((id >>> 24) / 255f - .5f) * crystal.fromY;
            // sound in places and rotten in others
            float rotten = Math.max(.15f, .6f + 2.2f * patch.fbm(u, v));
            return cell * inside * rotten * (.12f * (kind - 1) + .55f * lean);
        });
        for (int i = 0; i < mica.length; i++) canvas.tone[i] += mica[i];
        Marks.pits(canvas, 900, .006f, .014f, .7f);
        Marks.spalls(canvas, 20, .25f, .018f, .2f);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(8, .4f, .003f, .008f, .4f, 1.4f);
        cracks.apply(.07f);
        Grain.rough(canvas, .006f, .25f, .4f);
        Grain.stain(canvas, .2f, .1f);
    }, null, canvas -> {
        Surfaces.lumps(canvas, 4f, .28f);
        Marks.spalls(canvas, 35, 1.8f, .12f, .15f);
        Marks.spalls(canvas, 90, .6f, .045f, .2f);
        Marks.pits(canvas, 500, .03f, .12f, .6f);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(5, 6f, .018f, .035f, .15f, .25f);
        cracks.branching(5, 5f, .015f, .03f, 1.7f, .25f);
        cracks.apply(.08f);
        Surfaces.clouds(canvas, .16f);
    });

    /** Basalt columns from the side: upright, parted by deep joints and broken here and there across. */
    private static void columns(Canvas canvas) {
        int     count = canvas.cells(1.1f), seed = canvas.next();
        Fractal stray = canvas.fractal(2f, .6), body = canvas.fractal(1.5f, .55);
        float   wide = canvas.metres / count;
        canvas.add((u, v) -> {
            // columns of unequal width
            float x = count * u + 1.1f * stray.fbm(u, v) + .8f * Noise.gradient(u, .3f, count / 2, 1, seed);
            int   i = Noise.floor(x), k = Math.floorMod(i, count);
            float f = x - i;
            // each column a flat or two, standing out its own way
            float turn = Noise.unit(k, 1, seed) - .5f;
            float z = wide * (.16f * Noise.unit(k, 2, seed) + .3f * turn * (f - .5f)
                    + .1f * Math.min(1, Math.min(f * 3, (1 - f) * 3)));
            float joint = Math.min(f, 1 - f) * wide;
            z -= .08f * (1 - Noise.smooth(0, .05f, joint));
            float s = 7 * v + Noise.unit(k, 3, seed) + .6f * stray.fbm(v, u);
            int   j = Noise.floor(s);
            float g = s - j;
            int   broke = Noise.hash(k, Math.floorMod(j, 7), seed);
            z += .24f * ((broke & 255) / 255f - .5f) * Noise.smooth(0, .006f, g) * Noise.smooth(0, .006f, 1 - g);
            return z + .09f * body.fbm(u, v);
        });
        Marks.spalls(canvas, 60, .6f, .08f, .3f);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(30, 1f, .012f, .025f, .1f, 1.6f);
        cracks.apply(.08f);
    }

    /** The fine-grained, pocked surface of a lava. */
    private static void dense(Canvas canvas) {
        Fractal rough = canvas.fractal(.08f, .65);
        canvas.add((u, v) -> .009f * rough.fbm(u, v));
        Marks.spalls(canvas, 24, .2f, .016f, .2f);
        Marks.pits(canvas, 500, .003f, .022f, .7f);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(14, .3f, .0024f, .006f, 1.57f, .5f);
        cracks.apply(.08f);
        Grain.rough(canvas, .006f, .25f, .5f);
        Grain.speckle(canvas, .006f, .2f);
        Grain.stain(canvas, .2f, .14f);
    }
}
