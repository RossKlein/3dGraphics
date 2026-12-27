package Ross.Modules.stone;

import Ross.Modules.texture.Canvas;
import Ross.Modules.texture.Cells;
import Ross.Modules.texture.Conchoids;
import Ross.Modules.texture.Cracks;
import Ross.Modules.texture.Fractal;
import Ross.Modules.texture.Grain;
import Ross.Modules.texture.Marks;
import Ross.Modules.texture.Noise;

/** Stones that are none of the four: granite. */
final class OtherRecipes {

    private OtherRecipes() { }

    static final StoneRecipe GRANITE = new StoneRecipe("20", "Weathered granite", false, StoneRecipe.Colour.WHITE, false, canvas -> {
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
        Conchoids chips = new Conchoids(canvas, .1f, .016f);
        chips.field(200, .12f, .03f, .09f);
        chips.apply(.001f, .005f, .08f, 0, 0);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(8, .4f, .003f, .008f, .4f, 1.4f);
        cracks.apply(.07f);
        Grain.rough(canvas, .006f, .25f, .4f);
        Grain.stain(canvas, .2f, .1f);
    }, null, canvas -> {
        Surfaces.lumps(canvas, 4f, .28f);
        Conchoids breaks = new Conchoids(canvas, 1.3f, .28f);
        breaks.knots(15, 10, 1.8f, .2f, .14f);
        breaks.apply(.025f, .06f, .35f, .08f, .14f);
        Marks.pits(canvas, 160, .025f, .06f, .9f);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(5, 6f, .018f, .035f, .15f, .25f);
        cracks.branching(5, 5f, .015f, .03f, 1.7f, .25f);
        cracks.apply(.08f);
        Surfaces.clouds(canvas, .16f);
    });
}
