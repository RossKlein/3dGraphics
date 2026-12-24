package Ross.Modules.stone;

import Ross.Modules.texture.Canvas;
import Ross.Modules.texture.Cracks;
import Ross.Modules.texture.Fractal;
import Ross.Modules.texture.Marks;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Steps;

/** Sandstones: flowing laminae, stepped torn edges and a fine sandy grain. */
final class SandstoneRecipes {

    private SandstoneRecipes() { }

    static final StoneRecipe LAMINAE = new StoneRecipe("Cream laminae", false, false, true,
            canvas -> {
                Surfaces.lumps(canvas, .2f, .005f);
                Steps.flakes(canvas, .45f, .009f, .1f);
                Steps.flakes(canvas, .18f, .005f, .1f);
                Surfaces.sand(canvas, .5f);
            },
            canvas -> {
                Surfaces.lumps(canvas, .2f, .004f);
                Steps.laminae(canvas, 24, .04f, .3f, .009f, .005f);
                Steps.laminae(canvas, 73, .04f, .4f, .0016f, .0008f);
                Surfaces.sand(canvas, .5f);
            },
            canvas -> {
                Surfaces.lumps(canvas, 2.5f, .16f);
                Steps.laminae(canvas, 19, .09f, .3f, .04f, .03f);
                Steps.laminae(canvas, 47, .09f, .3f, .012f, .006f);
                Steps.flakes(canvas, 3f, .06f, .1f);
                Steps.flakes(canvas, 1f, .025f, .14f);
                Surfaces.clouds(canvas, .14f);
            });

    static final StoneRecipe FLAGSTONE = new StoneRecipe("Torn flagstone", true, false, true,
            canvas -> {
                Steps.nested(canvas, .65f, .012f);
                Cracks cracks = new Cracks(canvas);
                cracks.crescents(14, .09f, .0026f, .006f, .002f);
                cracks.branching(9, .3f, .0024f, .005f, .3f, .7f);
                cracks.apply(.06f);
                Surfaces.sand(canvas, .28f);
            },
            canvas -> {
                Steps.laminae(canvas, 21, .045f, .38f, .009f, .005f);
                Steps.nested(canvas, .25f, .004f);
                Surfaces.sand(canvas, .45f);
            },
            canvas -> {
                Surfaces.lumps(canvas, 3f, .2f);
                Steps.nested(canvas, 3.5f, .065f);
                Steps.laminae(canvas, 9, .12f, .25f, .06f, .04f);
                Surfaces.clouds(canvas, .12f);
            });

    static final StoneRecipe WARPED = new StoneRecipe("Flowing bed", true, false, true,
            canvas -> flowing(canvas, 13, .007f, 1f), canvas -> flowing(canvas, 22, .01f, 1.6f),
            canvas -> {
                Surfaces.lumps(canvas, 4f, .2f);
                flowing(canvas, 8, .11f, 1.5f);
                Marks.spalls(canvas, 40, .8f, .05f, .2f);
                Surfaces.clouds(canvas, .14f);
            });

    static final StoneRecipe CROSS = new StoneRecipe("Cross-bedded", false, false, true,
            canvas -> {
                Surfaces.lumps(canvas, .2f, .005f);
                Steps.flakes(canvas, .4f, .008f, .1f);
                Steps.flakes(canvas, .15f, .004f, .1f);
                Surfaces.sand(canvas, .55f);
            },
            canvas -> {
                crossBeds(canvas, 4, 36, .007f, .004f);
                Surfaces.sand(canvas, .5f);
            },
            canvas -> {
                Surfaces.lumps(canvas, 3f, .14f);
                crossBeds(canvas, 7, 56, .03f, .08f);
                Steps.flakes(canvas, 2f, .04f, .12f);
                Surfaces.clouds(canvas, .12f);
            });

    static final StoneRecipe SPALLED = new StoneRecipe("Spalled freestone", false, false, false,
            canvas -> {
                Surfaces.lumps(canvas, .2f, .007f);
                Marks.spalls(canvas, 25, .24f, .014f, .22f);
                Marks.spalls(canvas, 170, .06f, .006f, .28f);
                Cracks cracks = new Cracks(canvas);
                cracks.crescents(30, .04f, .0026f, .004f, .0015f);
                cracks.apply(.06f);
                Surfaces.sand(canvas, .55f);
            }, null,
            canvas -> {
                Surfaces.lumps(canvas, 2.5f, .18f);
                Marks.spalls(canvas, 45, 1.5f, .13f, .2f);
                Marks.spalls(canvas, 200, .5f, .045f, .25f);
                Steps.flakes(canvas, 2.5f, .035f, .12f);
                Cracks cracks = new Cracks(canvas);
                cracks.crescents(40, .5f, .025f, .045f, .02f);
                cracks.branching(7, 4f, .03f, .06f, 1.5f, .35f);
                cracks.apply(.08f);
                Surfaces.clouds(canvas, .12f);
            });

    /** Laminae folded by three rounds of warping, each a fractal of its own. */
    private static void flowing(Canvas canvas, int count, float step, float banded) {
        Fractal[] f = new Fractal[6];
        for (int i = 0; i < f.length; i++) f[i] = canvas.fractal(canvas.metres * (i < 2 ? .45f : .3f), .5);
        float face = 2.4f / 1024 * count;
        canvas.add((u, v) -> {
            float ax = .06f * f[0].fbm(u, v), ay = .12f * f[1].fbm(u, v);
            float bx = .05f * f[2].fbm(u + ax, v + ay), by = .09f * f[3].fbm(u + ax, v + ay);
            float cy = .05f * f[4].fbm(u + bx, v + by);
            float s = count * (v + ay * .5f + by + cy) + .5f * banded * f[5].fbm(u + bx, v + by);
            int   i = Noise.floor(s);
            float t = s - i;
            // shelving layers, each ending in a step whose height comes and goes
            float high = step * Math.max(0, .7f + 2 * f[5].fbm(u + .3f, v + .6f));
            float ramp = t < 1 - face ? t / (1 - face) : (1 - t) / face;
            return high * ramp;
        });
        if (canvas.metres < 5) {
            Surfaces.lumps(canvas, .2f, .005f);
            Surfaces.sand(canvas, .45f);
        }
    }

    /**
     * Sets of laminae lying one on the other at their own angles, each cut off by the next.
     *
     * @param sets  of laminae up the tile
     * @param lines laminae up the tile
     * @param step  height of one lamina's edge, metres
     * @param ledge height by which the sets differ, metres
     */
    private static void crossBeds(Canvas canvas, int sets, int lines, float step, float ledge) {
        Fractal bound = canvas.fractal(canvas.metres * .4f, .5), tear = canvas.fractal(canvas.metres / lines * 2, .62);
        int     seed = canvas.next(), along = 5;
        float   face = 2.4f / 1024 * lines;
        canvas.add((u, v) -> {
            float rough = tear.fbm(u, v);
            float at = sets * (v + .07f * bound.fbm(u, v)) + .12f * rough;
            int   set = Noise.floor(at);
            int   k = Math.floorMod(set, sets);
            // each set leans its own way: a whole number of laminae are gained over the tile's width
            int   lean = (Noise.hash(k, 1, seed) & 1) == 0 ? 9 : -6;
            float s = lines * v + lean * u + .5f * rough + 1.2f * bound.fbm(u + .5f, v);
            float t = s - Noise.floor(s);
            float strong = Math.max(0, .2f + 2.2f * Noise.fbm(u, v, along, along * 2, 3, .6f, seed + 2));
            float ramp = t < 1 - face ? t / (1 - face) : (1 - t) / face;
            float within = at - set;
            float here = ledge * (Noise.unit(k, 5, seed) - .5f);
            float below = ledge * (Noise.unit(Math.floorMod(set - 1, sets), 5, seed) - .5f);
            return step * strong * ramp + below + (here - below) * Noise.smooth(0, sets * .0025f, within);
        });
    }
}
