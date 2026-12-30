package Ross.Modules.stone;

import Ross.Modules.texture.Canvas;
import Ross.Modules.texture.Fractal;
import Ross.Modules.texture.Grain;

/** What several stones have on their surfaces: grain, and the gentle unevenness under everything else. */
final class Surfaces {

    private Surfaces() { }

    /** Fractal unevenness, its coarsest features {@code size} across and about {@code high} from low to high. */
    static void lumps(Canvas canvas, float size, float high) {
        Fractal lumps = canvas.fractal(size, .48);
        canvas.add((u, v) -> high * lumps.fbm(u, v) * 2);
    }

    /** Fine sandy grain. */
    static void sand(Canvas canvas, float slope) {
        Grain.rough(canvas, .006f, slope * .8f, .3f);
        Grain.rough(canvas, .014f, slope * .3f, .6f);
        Grain.beads(canvas, .011f, .0012f, .08f);
        Grain.speckle(canvas, .006f, .28f);
        Grain.stain(canvas, .2f, .1f);
    }

    /** The soft crumbly surface of a chalky stone. */
    static void chalk(Canvas canvas, float slope) {
        Fractal crumbs = canvas.fractal(.05f, .75);
        canvas.add((u, v) -> .006f * slope * crumbs.ridged(u, v));
        Grain.rough(canvas, .006f, slope * .6f, .4f);
        Grain.speckle(canvas, .007f, .2f);
        Grain.stain(canvas, .2f, .14f);
    }

    /** The coarse grain of a massive rock. */
    static void coarse(Canvas canvas, float slope) {
        Fractal rubble = canvas.fractal(.07f, .7);
        canvas.add((u, v) -> .009f * slope * rubble.fbm(u, v) * 2);
        Grain.rough(canvas, .007f, slope * .7f, .3f);
        Grain.beads(canvas, .016f, .0025f, .1f);
        Grain.speckle(canvas, .009f, .3f);
        Grain.stain(canvas, .2f, .12f);
    }

    /** Stains that are seen from far off: clouds in the material of the large texture. */
    static void clouds(Canvas canvas, float strength) {
        Grain.stain(canvas, 3f, strength);
    }
}
