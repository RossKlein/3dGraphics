package Ross.Modules.soil;

import Ross.Modules.texture.Ground;
import Ross.Modules.texture.Leaves;
import Ross.Modules.texture.Leaves.Shape;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Pebbles;
import Ross.Modules.texture.Strokes;

/** Forest floors of dead leaves, for {@link Soil}. Counts are for one tile of {@link SoilRecipe#METRES} a side. */
final class Litter {

    private static final Shape[] ALL    = {Shape.LANCE, Shape.OVAL, Shape.HEART, Shape.LOBED, Shape.LANCE};
    private static final Shape[] NARROW = {Shape.LANCE, Shape.LANCE, Shape.OVAL};
    private static final Shape[] LARGE  = {Shape.OVAL, Shape.LANCE, Shape.OVAL, Shape.LOBED};

    private static final int[] BROWNS = {0x7A5C3A, 0x66503A, 0x8C6E4A, 0x5A4634, 0x74685A, 0x8E8070, 0x4C3A28};

    private Litter() { }

    /** Whole leaves, thick over each other, with a few large curled ones and some that fell not long ago. */
    static void thick(Painting p) {
        Ground.earth(p, 0x3A2C1E, 0x5C4830, .020f, .008f);
        dead(p, 5600, .07f, .16f, ALL,   .008f, .15f, .08f, 0x4C3A28, 0x5A4634, 0x66503A);
        twigs(p, 240, .34f, .009f, 0x4A3826, 0x6A5640, 0x7C6C58);
        dead(p, 6400, .09f, .22f, ALL,   .011f, .14f, .06f, BROWNS);
        dead(p, 420,  .20f, .34f, LARGE, .022f, .12f, .05f, 0x86694A, 0x7A5C3A, 0x8A7252, 0x6E6254, 0x7C6E60);
        dead(p, 480,  .09f, .19f, ALL,   .010f, .10f, .03f, 0xA0763C, 0xA88A48, 0x9A5E34);
        Ground.grain(p, .12f, .0005f);
    }

    /** What has all but become earth: crumbs and torn bits on dark ground, with a few leaves still whole. */
    static void rotted(Painting p) {
        Ground.earth(p, 0x44341F, 0x6E5A3E, .024f, .010f);
        crumbs(p, 11000, .008f, .020f, 0x5A4630, 0x3E3022, 0x74604A);
        dead(p, 8000, .030f, .080f, ALL,    .004f, .55f, .20f, 0x4C3A28, 0x66503A, 0x74685A, 0x7A5C3A);
        twigs(p, 420, .26f, .007f, 0x3A2E1E, 0x5E4C38);
        dead(p, 2600, .080f, .175f, NARROW, .006f, .45f, .28f, BROWNS);
        dead(p, 1500, .020f, .050f, ALL,    .003f, .50f, .10f, 0x968672, 0x8C6E4A);
        Ground.grain(p, .15f, .0007f);
    }

    /**
     * Dead leaves, each lying on those before it.
     *
     * @param curl most that one curls, metres
     */
    private static void dead(Painting p, int count, float small, float large, Shape[] shapes, float curl, float tear,
                             float rot, int... colours) {
        p.scatter(count, (x, y) -> {
            float length = small + (large - small) * (float) Math.pow(p.range(0, 1), 1.5);
            Shape shape  = shapes[p.random.nextInt(shapes.length)];
            float wide   = length * switch (shape) {
                case LANCE -> p.range(.26f, .42f);
                case OVAL  -> p.range(.45f, .68f);
                case HEART -> p.range(.65f, .9f);
                case LOBED -> p.range(.45f, .62f);
            };
            int   colour = p.vary(p.pick(colours), .13f, .04f);
            float z      = Pebbles.rest(p, x, y, length / 3) + .0032f;
            float bend   = curl * p.range(.15f, 1) * (p.chance(.8) ? 1 : -.5f);
            Leaves.dead(p, x, y, p.angle(), length, wide, shape, z, bend, tear * p.range(.4f, 1.6f),
                    p.chance(.6) ? rot * p.range(.3f, 1.6f) : 0, colour, Painting.mix(colour, 0xC8B490, .3f));
        });
    }

    private static void twigs(Painting p, int count, float length, float width, int... colours) {
        p.scatter(count, (x, y) -> Strokes.twig(p, x, y, length * p.range(.5f, 1.6f), width * p.range(.6f, 1.4f),
                p.vary(p.pick(colours), .15f, .04f)));
    }

    private static void crumbs(Painting p, int count, float small, float large, int... colours) {
        p.scatter(count, (x, y) -> {
            float half = p.range(small, large) / 2, wide = half * p.range(.6f, .95f), thick = wide * .7f * p.range(.7f, 1.3f);
            Pebbles.stone(p, x, y, half, wide, p.angle(), thick, Pebbles.rest(p, x, y, wide) - thick * .15f, .8f, .2f,
                    p.vary(p.pick(colours), .09f, .025f), -1);
        });
    }
}
