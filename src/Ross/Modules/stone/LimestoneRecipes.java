package Ross.Modules.stone;

import Ross.Modules.texture.Cracks;
import Ross.Modules.texture.Fractal;
import Ross.Modules.texture.Marks;
import Ross.Modules.texture.Steps;
import Ross.Modules.texture.Weathering;

/** Limestones: rough and chalky, with curved spalls, short dark crescent cracks and pits. */
final class LimestoneRecipes {

    private LimestoneRecipes() { }

    static final StoneRecipe CHALK = new StoneRecipe("6", "Chalk spall", false, StoneRecipe.Colour.WHITE, false, canvas -> {
        Surfaces.lumps(canvas, .16f, .008f);
        Marks.spalls(canvas, 10, .22f, .012f, .4f);
        Marks.spalls(canvas, 65, .05f, .005f, .4f);
        Steps.flakes(canvas, .35f, .006f, .14f);
        Cracks cracks = new Cracks(canvas);
        cracks.crescents(20, .035f, .002f, .005f, .0025f);
        cracks.branching(12, .1f, .0018f, .003f, 1.2f, 1.6f);
        cracks.apply(.06f);
        Marks.pits(canvas, 500, .003f, .012f, .6f);
        Surfaces.chalk(canvas, .6f);
    }, null, canvas -> {
        Surfaces.lumps(canvas, 2.5f, .2f);
        Marks.spalls(canvas, 14, 1.8f, .1f, .4f);
        Marks.spalls(canvas, 85, .45f, .03f, .4f);
        Steps.flakes(canvas, 2f, .035f, .14f);
        Cracks cracks = new Cracks(canvas);
        cracks.crescents(20, .45f, .018f, .05f, .025f);
        cracks.branching(6, 2f, .012f, .02f, 1.2f, 1.5f);
        cracks.apply(.06f);
        Surfaces.clouds(canvas, .14f);
    });

    static final StoneRecipe GULLIED = new StoneRecipe("7", "Gullied chalk", true, StoneRecipe.Colour.RED, false, canvas -> {
        Fractal body = canvas.fractal(.25f, .55);
        canvas.add((u, v) -> .04f * body.damped(u, v, .35f));
        Cracks cracks = new Cracks(canvas);
        cracks.crescents(36, .04f, .0028f, .005f, .002f);
        cracks.apply(.08f);
        Surfaces.chalk(canvas, .55f);
    }, null, canvas -> {
        Fractal body = canvas.fractal(4f, .55), warp = canvas.fractal(3f, .5);
        canvas.add((u, v) -> {
            float w = .05f * warp.fbm(u, v);
            return .6f * body.damped(u + w, v - w, .35f);
        });
        Marks.spalls(canvas, 120, .6f, .045f, .35f);
        Surfaces.clouds(canvas, .14f);
    });

    static final StoneRecipe FLAKED = new StoneRecipe("8", "Flaked limestone", true, StoneRecipe.Colour.WHITE, false, canvas -> {
        Fractal body = canvas.fractal(.4f, .48);
        canvas.add((u, v) -> .018f * body.hybrid(u, v));
        Steps.flakes(canvas, .55f, .012f, .06f);
        Steps.flakes(canvas, .25f, .007f, .14f);
        Marks.spalls(canvas, 45, .12f, .01f, .3f);
        Cracks cracks = new Cracks(canvas);
        cracks.crescents(24, .06f, .0028f, .007f, .0025f);
        cracks.branching(14, .2f, .0022f, .005f, 1.4f, 1.4f);
        cracks.apply(.07f);
        Marks.pits(canvas, 160, .003f, .01f, .5f);
        Surfaces.chalk(canvas, .3f);
    }, null, canvas -> {
        Fractal body = canvas.fractal(4f, .5), warp = canvas.fractal(3f, .55);
        canvas.add((u, v) -> {
            float w = .06f * warp.fbm(u, v);
            return .35f * body.hybrid(u + w, v + w);
        });
        Weathering.chip(canvas, 350, .3f, .025f);
        Steps.flakes(canvas, 3f, .05f, .1f);
        Steps.flakes(canvas, 1.1f, .04f, .12f);
        Surfaces.clouds(canvas, .14f);
    });

    static final StoneRecipe PITTED = new StoneRecipe("9", "Pitted limestone", true, StoneRecipe.Colour.WHITE, false, canvas -> {
        Fractal body = canvas.fractal(.3f, .55);
        canvas.add((u, v) -> .018f * body.hetero(u, v));
        Marks.pits(canvas, 2800, .003f, .016f, .7f);
        Surfaces.chalk(canvas, .5f);
    }, null, canvas -> {
        Fractal body = canvas.fractal(4f, .55);
        canvas.add((u, v) -> .22f * body.hetero(u, v));
        Marks.spalls(canvas, 90, .8f, .06f, .3f);
        Marks.pits(canvas, 1800, .025f, .13f, .7f);
        Marks.pits(canvas, 30, .15f, .45f, .5f);
        Surfaces.clouds(canvas, .16f);
    });

    static final StoneRecipe RAINWORN = new StoneRecipe("10", "Rain-grooved", true, StoneRecipe.Colour.RED, true, canvas -> {
        Surfaces.lumps(canvas, .3f, .02f);
        Weathering.rain(canvas, 30000, .6f);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(22, .35f, .0024f, .006f, -1.57f, .25f);
        cracks.apply(.07f);
        Marks.pits(canvas, 300, .003f, .012f, .6f);
        Surfaces.chalk(canvas, .3f);
    }, null, canvas -> {
        Fractal body = canvas.fractal(4f, .5), warp = canvas.fractal(4f, .5);
        canvas.add((u, v) -> {
            float w = .08f * warp.fbm(u, v);
            return .55f * body.fbm(u + w, v);
        });
        Weathering.rain(canvas, 30000, .6f);
        Weathering.crumble(canvas, 1.8f, 3);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(26, 3f, .016f, .035f, -1.57f, .2f);
        cracks.apply(.08f);
        Surfaces.clouds(canvas, .14f);
    });
}
