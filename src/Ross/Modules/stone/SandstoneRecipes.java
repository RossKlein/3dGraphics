package Ross.Modules.stone;

import Ross.Modules.texture.Canvas;
import Ross.Modules.texture.Cells;
import Ross.Modules.texture.Conchoids;
import Ross.Modules.texture.Cracks;
import Ross.Modules.texture.Fractal;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Steps;
import Ross.Modules.texture.Strata;

/** Sandstones: flowing laminae, stepped torn edges and a fine sandy grain. */
final class SandstoneRecipes {

    private SandstoneRecipes() { }

    static final StoneRecipe LAMINAE = new StoneRecipe("1", "Cream laminae", false, StoneRecipe.Colour.RED, true,
            canvas -> {
                Surfaces.lumps(canvas, .2f, .005f);
                Steps.flakes(canvas, .45f, .009f, .1f);
                Steps.flakes(canvas, .18f, .005f, .1f);
                Surfaces.sand(canvas, .5f);
            },
            canvas -> {
                Surfaces.lumps(canvas, .2f, .004f);
                Strata.lay(canvas, .13f, .008f, .35f, .02f);
                Surfaces.sand(canvas, .5f);
            },
            canvas -> {
                Surfaces.lumps(canvas, 2.5f, .16f);
                Strata.lay(canvas, 1.15f, .085f, 2.4f, .22f);
                Strata.lay(canvas, .4f, .016f, .8f, .1f);
                Steps.flakes(canvas, 1f, .025f, .14f);
                Surfaces.clouds(canvas, .14f);
            });

    static final StoneRecipe FLAGSTONE = new StoneRecipe("2", "Torn flagstone", true, StoneRecipe.Colour.WHITE, true,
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

    static final StoneRecipe WARPED = new StoneRecipe("3", "Flowing bed", true, StoneRecipe.Colour.RED, true,
            canvas -> flowing(canvas, 13, .007f, 1f),
            canvas -> {
                Surfaces.lumps(canvas, .25f, .006f);
                Strata.lay(canvas, .1f, .009f, .5f, .045f);
                Surfaces.sand(canvas, .45f);
            },
            canvas -> {
                Surfaces.lumps(canvas, 4f, .25f);
                Strata.lay(canvas, .85f, .075f, 3f, .5f);
                Strata.lay(canvas, .3f, .014f, 1.1f, .4f);
                Surfaces.clouds(canvas, .14f);
            });

    static final StoneRecipe CROSS = new StoneRecipe("4", "Cross-bedded", false, StoneRecipe.Colour.WHITE, true,
            canvas -> {
                Surfaces.lumps(canvas, .2f, .005f);
                Steps.flakes(canvas, .4f, .008f, .1f);
                Steps.flakes(canvas, .15f, .004f, .1f);
                Surfaces.sand(canvas, .55f);
            }, null,
            canvas -> {
                Surfaces.lumps(canvas, 2.5f, .2f);
                lenses(canvas, 3, 5, .46f, .075f);
                Conchoids breaks = new Conchoids(canvas, 1.2f, .22f);
                breaks.knots(12, 9, 1.1f, .2f, .1f);
                breaks.apply(.012f, .05f, .2f, .1f, .1f);
                Surfaces.clouds(canvas, .12f);
            });

    static final StoneRecipe SPALLED = new StoneRecipe("5", "Spalled freestone", false, StoneRecipe.Colour.RED, false,
            canvas -> {
                Surfaces.lumps(canvas, .2f, .007f);
                chips(canvas, 260);
                Surfaces.sand(canvas, .55f);
            }, null,
            canvas -> {
                Surfaces.lumps(canvas, 2.5f, .18f);
                Conchoids breaks = new Conchoids(canvas, 1.1f, .24f);
                breaks.knots(17, 11, 1.5f, .16f, .14f);
                breaks.apply(.025f, .06f, .35f, .12f, .14f);
                Steps.flakes(canvas, 2.5f, .035f, .12f);
                Cracks cracks = new Cracks(canvas);
                cracks.branching(7, 4f, .03f, .06f, 1.5f, .35f);
                cracks.apply(.08f);
                Surfaces.clouds(canvas, .12f);
            });

    /** Of high walls: level beds with sharp lips, cut by upright flutes that water has worn. */
    static final StoneRecipe STREAKED = new StoneRecipe("21", "Streaked sandstone", false,
            StoneRecipe.Colour.RED, true,
            canvas -> {
                Surfaces.lumps(canvas, .3f, .008f);
                Steps.flakes(canvas, .5f, .009f, .1f);
                Steps.flakes(canvas, .2f, .005f, .1f);
                Surfaces.sand(canvas, .5f);
            },
            canvas -> {
                Surfaces.lumps(canvas, .25f, .006f);
                Strata.lay(canvas, .16f, .009f, .4f, .025f);
                bands(canvas, .07f, .22f);
                Surfaces.sand(canvas, .5f);
            },
            canvas -> {
                Surfaces.lumps(canvas, 3f, .2f);
                Strata.lay(canvas, 1.9f, .15f, 4f, .2f);
                Strata.lay(canvas, .5f, .03f, 1.4f, .1f);
                flutes(canvas, 2.1f, .13f);
                Steps.flakes(canvas, 1.6f, .04f, .14f);
                Cracks cracks = new Cracks(canvas);
                cracks.branching(6, 4f, .025f, .05f, 1.57f, .2f);
                cracks.apply(.08f);
                bands(canvas, .6f, .3f);
                Surfaces.clouds(canvas, .16f);
            });

    /** Level layers of lighter and darker sand, about {@code thick} metres each, that waver and fade along the way. */
    private static void bands(Canvas canvas, float thick, float strength) {
        Fractal warp = canvas.fractal(thick * 6, .5);
        int     along = canvas.cells(thick * 14), up = canvas.cells(thick), seed = canvas.next();
        canvas.tint((u, v) -> strength * 2
                * Noise.fbm(u, v + thick / canvas.metres * 1.2f * warp.fbm(u, v), along, up, 3, .55f, seed));
    }

    /**
     * Upright grooves between rounded ribs, that come and go.
     *
     * @param wide metres from one to the next, about
     * @param deep metres
     */
    private static void flutes(Canvas canvas, float wide, float deep) {
        Fractal warp = canvas.fractal(wide * 3, .55), where = canvas.fractal(canvas.metres * .4f, .5);
        int     across = canvas.cells(wide), up = canvas.cells(wide * 7), seed = canvas.next();
        canvas.add((u, v) -> {
            float rib = Math.min(1, Math.abs(2.6f * Noise.gradient(u + .25f * wide / canvas.metres * warp.fbm(u, v), v, across, up, seed)));
            float amount = Noise.smooth(-.12f, .22f, where.fbm(u, v));
            return deep * amount * rib * (2 - rib);
        });
    }

    /** Laminae folded by three rounds of warping, each a fractal of its own. */
    private static void flowing(Canvas canvas, int count, float step, float banded) {
        Fractal[] f = new Fractal[6];
        for (int i = 0; i < f.length; i++) f[i] = canvas.fractal(canvas.metres * (i < 2 ? .45f : .3f), .5);
        float face = 2.4f / 1024 * count;
        Fractal patch = canvas.fractal(canvas.metres * .5f, .55);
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
            // strong in places and all but gone in others
            return high * ramp * (.15f + 1.35f * Noise.smooth(-.15f, .2f, patch.fbm(u, v)));
        });
        if (canvas.metres < 5) {
            Surfaces.lumps(canvas, .2f, .005f);
            Surfaces.sand(canvas, .45f);
        }
    }

    /** Small ragged breaks, all much alike so that none is known again where the texture repeats. */
    private static void chips(Canvas canvas, int count) {
        Conchoids chips = new Conchoids(canvas, .1f, .016f);
        chips.field(count, .1f, .03f, .09f);
        chips.apply(.001f, .005f, .08f, 0, 0);
    }

    /**
     * Sets of laminae in lens-shaped bodies of unequal size, each dipping and curving its own way, cut off by its
     * neighbours and worn.
     *
     * @param across  sets across the tile, and {@code up} up it
     * @param spacing metres between the laminae of a set, about
     * @param step    height of one lamina's edge, metres
     */
    private static void lenses(Canvas canvas, int across, int up, float spacing, float step) {
        Cells   sets = new Cells(across, up, canvas.next());
        Fractal bend = canvas.fractal(canvas.metres * .25f, .5), tear = canvas.fractal(spacing * 2, .6);
        float   wide = canvas.metres / across, tall = canvas.metres / up;
        float   texel = canvas.metres / canvas.texels;
        int     seed = canvas.next(), patches = canvas.cells(spacing * 4);
        canvas.add((u, v) -> {
            sets.at(u + .09f * bend.fbm(u, v), v + .09f * bend.fbm(v, u));
            int   id = sets.id;
            float x = sets.fromX * wide, y = sets.fromY * tall;
            float dip = (((id & 255) / 255f) - .5f) * 1.1f;
            float curve = (((id >>> 8 & 255) / 255f) - .5f) * 2.2f / wide;
            float s = (y + dip * x + curve * x * x) / spacing;
            // no two laminae as far apart, and none straight for long
            s += 1.3f * Noise.gradient(.37f, v + (id & 15) / 16f, 1, canvas.cells(spacing * 2.3f), seed)
                    + .5f * tear.fbm(u, v) + 1.6f * bend.fbm(u + .3f, v + .7f);
            int   i = Noise.floor(s);
            float t = s - i;
            float strong = Math.max(0, Noise.fbm(u, v, patches, patches, 3, .55f, seed + 1) * 3f
                    + Noise.unit(i, id & 1023, seed) - .25f);
            float face = 5 * texel / spacing;
            float ledge = Noise.smooth(0, face, t) * (1 - t) * (1 - t);
            float inside = Noise.smooth(0, .09f, sets.border);
            return inside * (step * Math.min(1.5f, strong) * ledge
                    + 2.5f * step * ((id >>> 16 & 255) / 255f - .5f));
        });
    }}
