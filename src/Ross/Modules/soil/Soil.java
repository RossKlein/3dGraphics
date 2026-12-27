package Ross.Modules.soil;

import Ross.Modules.texture.Ground;
import Ross.Modules.texture.Leaves;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Pebbles;
import Ross.Modules.world.terrain.surface.GroundType;

import java.util.function.Consumer;

/**
 * The close-up looks that sand and forest floors have. Where each lies is decided in {@code common/soil.glsl}, which knows them by their
 * ordinals. Upward in a texture of sand is towards the water.
 */
public enum Soil {
    /** Washed smooth, with a few shells: in the shallows and at the waterline. */
    WASHED(GroundType.WET_SAND, .8f, Soil::washed),
    /** Broad ripples and many shells: what the water has left further up. */
    SHELLS(GroundType.SAND, .8f, Soil::shelly),
    /** Dry and loose, all but plain: everywhere else. */
    LOOSE(GroundType.SAND, .8f, Soil::loose),
    /** Dead leaves, thick over each other. */
    LEAVES(GroundType.DENSE_JUNGLE, .55f, Litter::thick),
    /** Dead leaves that have all but become earth. */
    ROTTED(GroundType.SWAMP_FOREST, .55f, Litter::rotted);

    /** The share of the painted slopes that the light is to see. */
    final float relief;

    final GroundType kind;
    final Consumer<Painting> paint;

    Soil(GroundType kind, float relief, Consumer<Painting> paint) {
        this.kind   = kind;
        this.relief = relief;
        this.paint  = paint;
    }

    /** The colour that the whole has from far off, as {@code 0xRRGGBB}. That of leaves is without the moss, which is not painted. */
    int mean() {
        return kind.litter() != null ? kind.colour : Painting.mix(kind.colour, kind.second, kind.share);
    }

    private static void washed(Painting p) {
        Ground.earth(p, 0xD2BC8C, 0xE0CC9C, .010f, .0006f, .24f);
        Ground.ripples(p, 1, 3, .100f, 1.0f, 2.4f, .12f, 0xC4AF80, 0xEEDFB2);
        grit(p, 5000, .006f, .014f, 0xCDB98A, 0xF0E4C4);
        shells(p, 260, .020f, .052f);
        Ground.grain(p, .06f, .0006f, 0);
    }

    private static void shelly(Painting p) {
        Ground.earth(p, 0xE0CA94, 0xEEDCAC, .010f, .0014f, .24f);
        Ground.ripples(p, 1, 3, .110f, .9f, 2.4f, .12f, 0xDAC48E, 0xF4E6BA);
        grit(p, 6000, .006f, .016f, 0xD9C48E, 0xF4ECD0);
        shells(p, 800, .014f, .036f);
        shells(p, 280, .040f, .080f);
        Ground.grain(p, .08f, .0012f, 0);
    }

    private static void loose(Painting p) {
        Ground.earth(p, 0xE6D29E, 0xEAD8A6, .012f, .0032f, .06f);
        grit(p, 2800, .006f, .014f, 0xDCC691, 0xF2E8C8);
        Ground.grain(p, .07f, .0018f, 0);
    }
    /** Coarse grains, resting on what is there. */
    private static void grit(Painting p, int count, float small, float large, int... colours) {
        p.scatter(count, (x, y) -> {
            float half   = p.range(small, large) / 2;
            float wide   = half * p.range(.6f, .95f);
            float thick  = wide * .6f * p.range(.7f, 1.3f);
            int   colour = p.vary(p.pick(colours), .05f, .02f);
            Pebbles.stone(p, x, y, half, wide, p.angle(), thick, Pebbles.rest(p, x, y, wide) - thick * .15f, .4f, .15f,
                    colour, -1);
        });
    }

    /** Broken and whole shells: fans with ribs, pale. */
    private static void shells(Painting p, int count, float small, float large) {
        p.scatter(count, (x, y) -> {
            float size   = p.range(small, large);
            int   colour = p.vary(p.pick(0xFFFAF0, 0xF4C8B4, 0xFFF0DC, 0xE0D4CC, 0xD8A48C), .06f, .02f);
            Leaves.leaf(p, x, y, p.angle(), size, size * p.range(.6f, 1.1f),
                    p.chance(.6) ? Leaves.Shape.HEART : Leaves.Shape.OVAL,
                    p.heightAt(x, y) + size * .12f, 0, -size * .2f, p.chance(.3) ? .2f : 0, colour,
                    Painting.mix(colour, 0x9C7C64, .5f));
        });
    }
}