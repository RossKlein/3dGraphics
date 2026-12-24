package Ross.Modules.stone;

import Ross.Modules.texture.Canvas;
import Ross.Modules.texture.Cracks;
import Ross.Modules.texture.Faults;
import Ross.Modules.texture.Fractal;
import Ross.Modules.texture.Grain;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Steps;
import Ross.Modules.texture.Weathering;

/** Slates: smooth cleavage faces with scalloped steps, and from the side many thin ragged layers. */
final class SlateRecipes {

    private SlateRecipes() { }

    static final StoneRecipe BLUE = new StoneRecipe("Blue slate", false, true, true,
            canvas -> {
                Steps.scallops(canvas, .9f, .018f, -.02f);
                Steps.scallops(canvas, .55f, .013f, .04f);
                Steps.scallops(canvas, .3f, .006f, .14f);
                skin(canvas, .12f);
                flecks(canvas, .55f);
            },
            canvas -> leaves(canvas, 38, .006f),
            canvas -> {
                Surfaces.lumps(canvas, 4f, .1f);
                Steps.scallops(canvas, 5f, .035f, .0f);
                Steps.scallops(canvas, 2.2f, .024f, .06f);
                Steps.scallops(canvas, .9f, .016f, .1f);
                Surfaces.clouds(canvas, .14f);
            });

    static final StoneRecipe RIVEN = new StoneRecipe("Riven slate", false, true, true,
            canvas -> {
                Steps.laminae(canvas, 5, .12f, .4f, .007f, .002f);
                Steps.scallops(canvas, .5f, .009f, .1f);
                Cracks cracks = new Cracks(canvas);
                cracks.branching(30, .12f, .0016f, .0016f, .35f, .12f);
                cracks.apply(-.2f);
                skin(canvas, .18f);
                flecks(canvas, .2f);
            },
            canvas -> {
                leaves(canvas, 21, .011f);
                Faults.cut(canvas, 700, .08f, .015f, .03f, .004f);
            },
            canvas -> {
                Surfaces.lumps(canvas, 3f, .14f);
                Steps.laminae(canvas, 9, .24f, .45f, .045f, .012f);
                Steps.laminae(canvas, 29, .24f, .45f, .015f, .004f);
                Cracks cracks = new Cracks(canvas);
                cracks.branching(40, 2f, .01f, .012f, .35f, .12f);
                cracks.apply(-.12f);
                Surfaces.clouds(canvas, .14f);
            });

    static final StoneRecipe PHYLLITE = new StoneRecipe("Wrinkled phyllite", true, true, true,
            canvas -> wrinkled(canvas, 1f),
            canvas -> {
                wrinkled(canvas, .5f);
                leaves(canvas, 30, .004f);
            },
            canvas -> {
                Fractal fold = canvas.fractal(4f, .5), warp = canvas.fractal(2f, .55);
                int     ridge = canvas.cells(.5f), seed = canvas.next();
                canvas.add((u, v) -> {
                    float w = warp.fbm(u, v);
                    float t = v + .1f * fold.fbm(u, v) + .02f * w;
                    float fine = Noise.gradient(u + .03f * w, t, ridge / 4, ridge, seed);
                    return .5f * fold.fbm(u + .05f * w, v) + .03f * fine * Math.max(0, .5f + 2 * fold.fbm(v, u));
                });
                Weathering.crumble(canvas, 1.1f, 3);
                Steps.flakes(canvas, 2.5f, .04f, .1f);
                Steps.flakes(canvas, 1f, .022f, .12f);
                Surfaces.clouds(canvas, .16f);
            });

    /** Very many thin leaves, broken off raggedly, as slate shows its side. */
    private static void leaves(Canvas canvas, int count, float step) {
        Steps.laminae(canvas, count, .025f, .55f, step * 1.7f, step * .8f);
        Steps.laminae(canvas, count * 3 - 2, .025f, .6f, step * .2f, step * .1f);
        Steps.flakes(canvas, .12f, .004f, .16f);
        skin(canvas, .2f);
        flecks(canvas, .2f);
    }

    /** The silky surface of a cleaved stone. */
    private static void skin(Canvas canvas, float slope) {
        // a cleaved face is nearly smooth, with a faint silk
        Grain.rough(canvas, .005f, slope * .45f, .7f);
        Grain.speckle(canvas, .005f, .16f);
        Grain.stain(canvas, .2f, .12f);
    }

    /** Pale scratches and scuffs. */
    private static void flecks(Canvas canvas, float strength) {
        Fractal warp = canvas.fractal(.3f, .6);
        int     along = canvas.cells(.16f), across = canvas.cells(.012f), where = canvas.next(), seed = canvas.next();
        canvas.tint((u, v) -> {
            float w = .05f * warp.fbm(u, v);
            float line = Noise.fbm(u + w, v + w, along, across, 3, .6f, seed);
            float patch = Noise.fbm(u, v, 9, 9, 4, .6f, where);
            return strength * Noise.smooth(.22f, .5f, line) * Noise.smooth(.05f, .35f, patch);
        });
    }

    /** Fine crinkles of a stone that has been squeezed. */
    private static void wrinkled(Canvas canvas, float strength) {
        Fractal fold = canvas.fractal(.3f, .5), warp = canvas.fractal(.15f, .55);
        int     crinkle = canvas.cells(.03f), seed = canvas.next();
        canvas.add((u, v) -> {
            float w = warp.fbm(u, v);
            float t = v + .03f * fold.fbm(u, v) + .01f * w;
            float fine = Noise.gradient(u + .01f * w, t, crinkle / 3, crinkle, seed);
            float amount = Math.max(0, .5f + 2 * fold.fbm(v, u));
            return .02f * fold.fbm(u + .05f * w, v) + .0035f * strength * fine * amount;
        });
        Weathering.crumble(canvas, 1.1f, 2);
        Steps.flakes(canvas, .4f, .007f, .12f);
        Steps.flakes(canvas, .14f, .004f, .14f);
        skin(canvas, .2f);
        flecks(canvas, .25f);
    }
}
