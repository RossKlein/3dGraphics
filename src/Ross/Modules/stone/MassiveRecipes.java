package Ross.Modules.stone;

import Ross.Modules.texture.Blocks;
import Ross.Modules.texture.Canvas;
import Ross.Modules.texture.Cells;
import Ross.Modules.texture.Conchoids;
import Ross.Modules.texture.Fractal;
import Ross.Modules.texture.Grain;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Weathering;

/** Pale massive rocks: lumpy relief, thin branching cracks and a coarse grain. */
final class MassiveRecipes {

    private MassiveRecipes() { }

    static final StoneRecipe CRAG = new StoneRecipe("12", "Ridged crag", true, StoneRecipe.Colour.WHITE, false, canvas -> {
        Fractal ridges = canvas.fractal(.25f, .5), warp = canvas.fractal(.15f, .55);
        canvas.add((u, v) -> {
            float w = .03f * warp.fbm(u, v);
            return .04f * ridges.ridged(u + w, v - w);
        });
        Surfaces.coarse(canvas, .5f);
    }, null, canvas -> {
        Fractal ridges = canvas.fractal(4.5f, .5), warp = canvas.fractal(2.5f, .55);
        canvas.add((u, v) -> {
            float w = .07f * warp.fbm(u, v);
            // drawn out along a slant, as rock breaks along its grain
            return .65f * ridges.ridged(u + w, v - w);
        });
        Weathering.crumble(canvas, 1.5f, 6);
        Surfaces.clouds(canvas, .14f);
    });

    static final StoneRecipe JOINTED = new StoneRecipe("13a", "Shifted blocks", true, StoneRecipe.Colour.WHITE, false,
            MassiveRecipes::blockGrain, null, canvas -> {
                Surfaces.lumps(canvas, 3f, .12f);
                Blocks.shift(canvas, 5, 5, .22f, .5f, .026f, .2f, .18f);
                Surfaces.clouds(canvas, .12f);
            });

    static final StoneRecipe STACKED = new StoneRecipe("13b", "Stacked blocks", true, StoneRecipe.Colour.RED, false,
            MassiveRecipes::blockGrain, null, canvas -> {
                Surfaces.lumps(canvas, 3f, .1f);
                Blocks.shift(canvas, 3, 6, .28f, .4f, .03f, .55f, .36f);
                Blocks.shift(canvas, 8, 8, .045f, .09f, 0, .06f, .08f);
                Surfaces.clouds(canvas, .12f);
            });

    static final StoneRecipe SLABBED = new StoneRecipe("13c", "Leaning slabs", true, StoneRecipe.Colour.RED, false,
            MassiveRecipes::blockGrain, null, canvas -> {
                Surfaces.lumps(canvas, 2f, .09f);
                Blocks.shift(canvas, 3, 3, .35f, 1.3f, .045f, .9f, .5f);
                Surfaces.clouds(canvas, .14f);
            });

    static final StoneRecipe FLINT_BOLD = new StoneRecipe("15a", "Shell: bold bowls", true, StoneRecipe.Colour.RED, false,
            MassiveRecipes::flintGrain, null, canvas -> {
                Surfaces.lumps(canvas, 4f, .1f);
                Conchoids bowls = new Conchoids(canvas, 2.2f, .42f);
                bowls.field(85, 3.2f, 1.1f, .19f);
                bowls.apply(.032f, .075f, .42f, .14f, .14f);
                Surfaces.clouds(canvas, .1f);
            });

    static final StoneRecipe FLINT_QUIET = new StoneRecipe("15c", "Shell: quiet", true, StoneRecipe.Colour.WHITE, false,
            MassiveRecipes::flintGrain, null, canvas -> {
                Surfaces.lumps(canvas, 3f, .16f);
                Conchoids bowls = new Conchoids(canvas, 1.3f, .22f);
                bowls.knots(12, 9, 1.3f, .24f, .19f);
                bowls.apply(.025f, .06f, .4f, .14f, .14f);
                loneCracks(canvas, .036f, .065f);
                Surfaces.clouds(canvas, .1f);
            });

    /** The grain of the jointed stones, with nothing in it that could be known again. */
    private static void blockGrain(Canvas canvas) {
        Surfaces.lumps(canvas, .2f, .006f);
        Surfaces.coarse(canvas, .45f);
    }

    /** A smooth, fine-grained face with small faint scars, all much alike so that none is known again. */
    private static void flintGrain(Canvas canvas) {
        Surfaces.lumps(canvas, .25f, .003f);
        Conchoids chips = new Conchoids(canvas, .12f, .012f);
        chips.field(420, .14f, .04f, .04f);
        chips.apply(.0004f, .005f, .05f, 0, 0);
        Grain.rough(canvas, .005f, .16f, .35f);
        Grain.speckle(canvas, .006f, .2f);
        Grain.stain(canvas, .2f, .1f);
    }

    /** One or two long cracks, of the shape of those of the crazed rock, with nothing branching from them. */
    private static void loneCracks(Canvas canvas, float width, float depth) {
        Cells   cells = new Cells(2, 2, canvas.next());
        Fractal wx = canvas.fractal(2.5f, .62), wy = canvas.fractal(2.5f, .62), gaps = canvas.fractal(6f, .55);
        float   block = canvas.metres / 2, stray = .5f / canvas.metres;
        for (int y = 0, i = 0; y < canvas.texels; y++) {
            float v = (y + .5f) / canvas.texels;
            for (int x = 0; x < canvas.texels; x++, i++) {
                float u = (x + .5f) / canvas.texels;
                float here = Noise.smooth(.02f, .2f, gaps.fbm(u, v));
                if (here <= 0) continue;
                cells.at(u + stray * wx.fbm(u, v), v + stray * wy.fbm(u, v));
                float near = 1 - cells.border * block / (width * (.4f + here));
                if (near <= 0) continue;
                canvas.height[i] -= depth * here * near;
                canvas.tone[i] -= .08f * here * near;
            }
        }
    }

    static final StoneRecipe CRAZED = new StoneRecipe("14", "Crazed rock", true, StoneRecipe.Colour.WHITE, false,
            canvas -> {
                Surfaces.lumps(canvas, .2f, .007f);
                crazed(canvas, .16f, .0025f, .005f);
                Surfaces.coarse(canvas, .5f);
            }, null,
            canvas -> {
                Surfaces.lumps(canvas, 4f, .25f);
                crazed(canvas, 2.6f, .02f, .045f);
                Surfaces.clouds(canvas, .12f);
            });

    /**
     * Cracks along cell borders at three sizes, the smaller only near the larger ones.
     *
     * @param block metres across the largest blocks
     * @param width of their cracks, metres
     */
    private static void crazed(Canvas canvas, float block, float width, float depth) {
        Fractal wx = canvas.fractal(block * .5f, .6), wy = canvas.fractal(block * .5f, .6);
        Fractal gaps = canvas.fractal(block, .55);
        float[] size = { 1f, .34f, .12f }, wide = { 1f, .65f, .5f }, deep = { 1f, .55f, .3f };
        Cells[] cells = new Cells[size.length];
        for (int i = 0; i < size.length; i++) {
            int across = canvas.cells(block * size[i]);
            cells[i] = new Cells(across, across, canvas.next());
        }
        float   texel = canvas.metres / canvas.texels;
        float[] stain = new float[canvas.tone.length];
        int[]   at = { 0 };
        canvas.add((u, v) -> {
            float stray = .09f * block / canvas.metres;
            float x = u + stray * wx.fbm(u, v), y = v + stray * wy.fbm(u, v);
            float open = gaps.fbm(u, v);
            float z = 0, near = 1, dark = 0;
            for (int i = 0; i < cells.length; i++) {
                cells[i].at(x, y);
                float away = cells[i].border * block * size[i];
                // blocks stand a little apart from each other, each with its own lean
                if (i < 2) {
                    int id = cells[i].id;
                    z += block * size[i] * .045f * Noise.smooth(0, .03f, cells[i].border)
                            * (((id & 255) / 255f - .5f) * 2 * cells[i].fromX
                             + ((id >>> 8 & 255) / 255f - .5f) * 2 * cells[i].fromY);
                }
                float here = near * Noise.smooth(-.16f - .08f * i, .1f, i == 0 ? open : -open + .12f * i);
                float w = Math.max(width * wide[i], texel) * (.5f + Math.max(0, here));
                if (away < w && here > .15f) {
                    z    -= depth * deep[i] * here * (1 - away / w);
                    dark  = Math.max(dark, here * (1 - away / w));
                }
                // the next size only close to a crack of this one
                float reach = block * (i == 0 ? .22f : .09f);
                near = (i == 0 ? 1 : near) * (1 - Noise.smooth(reach * .2f, reach, away));
            }
            stain[at[0]++] = dark;
            return z;
        });
        for (int i = 0; i < stain.length; i++) canvas.tone[i] -= .08f * stain[i];
    }
}
