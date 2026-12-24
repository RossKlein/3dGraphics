package Ross.Modules.stone;

import Ross.Modules.texture.Marks;
import Ross.Modules.texture.Canvas;
import Ross.Modules.texture.Cells;
import Ross.Modules.texture.Cracks;
import Ross.Modules.texture.Faults;
import Ross.Modules.texture.Fractal;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Weathering;

/** Pale massive rocks: lumpy relief, thin branching cracks and a coarse grain. */
final class MassiveRecipes {

    private MassiveRecipes() { }

    static final StoneRecipe LUMPY = new StoneRecipe("Lumpy pale", true, false, false, canvas -> {
        Fractal lumps = canvas.fractal(.18f, .55), wx = canvas.fractal(.2f, .55), wy = canvas.fractal(.2f, .55);
        canvas.add((u, v) -> .03f * lumps.fbm(u + .02f * wx.fbm(u, v), v + .02f * wy.fbm(u, v)) * 2);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(34, .18f, .0022f, .004f, 1.9f, .8f);
        cracks.apply(.1f);
        Surfaces.coarse(canvas, .6f);
    }, null, canvas -> {
        Fractal body = canvas.fractal(4f, .5), lumps = canvas.fractal(1.5f, .55);
        Fractal wx = canvas.fractal(4f, .55), wy = canvas.fractal(4f, .55);
        canvas.add((u, v) -> {
            float x = u + .07f * wx.fbm(u, v), y = v + .07f * wy.fbm(u, v);
            return .7f * body.fbm(x, y) + .16f * lumps.ridged(x, y);
        });
        Cracks cracks = new Cracks(canvas);
        cracks.branching(8, 5f, .016f, .03f, 1.9f, .5f);
        cracks.branching(24, 1.4f, .01f, .016f, .5f, 1.5f);
        cracks.apply(.1f);
        Surfaces.clouds(canvas, .14f);
    });

    static final StoneRecipe CRAG = new StoneRecipe("Ridged crag", true, false, false, canvas -> {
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

    static final StoneRecipe FAULTED = new StoneRecipe("Faulted block", true, false, false, canvas -> {
        Surfaces.lumps(canvas, .2f, .004f);
        Faults.cut(canvas, 800, .11f, .015f, .035f, .014f);
        Weathering.crumble(canvas, 2.2f, 2);
        Surfaces.coarse(canvas, .45f);
    }, null, canvas -> {
        Surfaces.lumps(canvas, 3f, .15f);
        Faults.cut(canvas, 300, 4f, .4f, .03f, .06f);
        Weathering.crumble(canvas, 2f, 4);
        Surfaces.clouds(canvas, .12f);
    });

    static final StoneRecipe CRAZED = new StoneRecipe("Crazed rock", true, false, false,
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

    static final StoneRecipe CONCHOID = new StoneRecipe("Shell fracture", false, false, false, canvas -> {
        facets(canvas, .6f, .075f, .16f, .014f);
        Marks.spalls(canvas, 22, .2f, .014f, .12f);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(9, .3f, .0024f, .006f, 1.3f, 1.2f);
        cracks.crescents(10, .1f, .0026f, .006f, .002f);
        cracks.apply(.08f);
        Surfaces.coarse(canvas, .25f);
    }, null, canvas -> {
        facets(canvas, 3.5f, .4f, 1.2f, .1f);
        Marks.spalls(canvas, 60, 1.1f, .09f, .15f);
        Cracks cracks = new Cracks(canvas);
        cracks.branching(9, 4f, .016f, .035f, 1.3f, .8f);
        cracks.apply(.08f);
        Surfaces.clouds(canvas, .12f);
    });

    /** Shell-shaped breaks at two sizes. */
    private static void facets(Canvas canvas, float size, float high, float small, float smallHigh) {
        Cells   large = new Cells(canvas.cells(size), canvas.cells(size), canvas.next());
        Cells   fine  = new Cells(canvas.cells(small), canvas.cells(small), canvas.next());
        Fractal warp  = canvas.fractal(size * .7f, .6), rough = canvas.fractal(small, .6);
        canvas.add((u, v) -> {
            float w = .7f * size / canvas.metres * warp.fbm(u, v), z = .7f * small / canvas.metres * rough.fbm(v, u);
            return high * large.faces(u + w, v - w, .9f, 1f, .7f)
                    + smallHigh * fine.faces(u + z, v + w, .8f, .8f, .6f);
        });
    }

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
