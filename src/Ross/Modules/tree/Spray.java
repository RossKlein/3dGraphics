package Ross.Modules.tree;

import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Strokes;

import java.util.Arrays;
import java.util.function.Consumer;

import static Ross.Modules.tree.Foliage.*;

/**
 * The leaves to choose from. Each is a spray: a twig with its leaves on a square of {@link #metres} that does not repeat,
 * growing from the middle of the lower edge, with nothing round it. Where nothing lies the height is {@link #NOTHING}.
 */
public enum Spray {
    /** Large, thick and glossy, with a pale midrib. */
    FIG("Rubber fig", .80f, Spray::fig),
    /** Feathers of small paired leaves. */
    MAHOGANY("Mahogany feathers", .90f, Spray::mahogany),
    /** Fans of seven leaflets on long stalks. */
    KAPOK("Kapok fans", .90f, Spray::kapok),
    /** Long hanging lances, the youngest red. */
    MANGO("Mango, young leaves red", .80f, Spray::mango),
    /** Few and very broad, heart-shaped. */
    HEART("Heart leaf", .90f, Spray::heart),
    /** Umbrellas of deep lobes. */
    CECROPIA("Cecropia umbrellas", 1.30f, Spray::cecropia),
    /** A haze of tiny leaflets, as in the wide flat crowns. */
    RAIN_TREE("Rain tree", .60f, Spray::rainTree),
    /** One arching frond. */
    PALM("Palm frond", 1.60f, Spray::palm),

    // Whole fronds of palms, which have no bunches. They come last, see LeafRecipe.layer. Their metres only say how large they are painted.

    COCONUT_FROND("Coconut frond", 2f, p -> PalmFrond.paint(p, PalmFrond.COCONUT)),
    CANE_FROND("Cane palm frond", 2f, p -> PalmFrond.paint(p, PalmFrond.CANE));

    /** Height of a texel on which nothing lies. */
    public static final float NOTHING = -1f;

    private static final float UP = (float) Math.PI / 2;

    public final String title;
    public final float  metres;
    private final Consumer<Painting> painter;

    Spray(String title, float metres, Consumer<Painting> painter) {
        this.title   = title;
        this.metres  = metres;
        this.painter = painter;
    }

    /** @param p of this spray's {@link #metres}, and not repeating */
    public void paint(Painting p) {
        Arrays.fill(p.height, NOTHING);
        painter.accept(p);
    }

    // ---- The sprays -------------------------------------------------------

    private static void fig(Painting p) {
        Form form = new Form(.62f, .62f, .07f, 15, .35f, .0007f, .03f);
        float m = p.metres, x = m / 2, y = 0, a = UP + .06f;
        int   leaves = 9;
        for (int k = 0; k < leaves; k++) {
            float step = m * .072f, s = k / (leaves - 1f);
            twig(p, x, y, a, step * 1.15f, .010f - .005f * s, 0x6A5A3C, .02f);
            x += step * cos(a);
            y += step * sin(a);
            float out = a + (k % 2 == 0 ? 1 : -1) * (1.15f - .75f * s) + p.range(-.12f, .12f);
            float length = m * (.36f - .10f * s) * p.range(.92f, 1.06f);
            stalked(p, x, y, out, .035f, length, length * .46f, form, .03f + .012f * k,
                    p.vary(Painting.mix(0x24491F, 0x3C6B2A, s), .08f, .03f), 0xB9C77A);
            a += p.range(-.08f, .08f);
        }
        // the sheath round the next leaf
        Strokes.blade(p, x, y, a, .13f, .014f, .1f, .16f, .17f, .01f, -.004f, .9f, 0x8C3B2C, 0xC2553A);
    }

    private static void mahogany(Painting p) {
        float m = p.metres;
        twig(p, m / 2, 0, UP, m * .42f, .011f, 0x6E5A44, .02f);
        float[] turn = {1.25f, -1.2f, .72f, -.70f, .22f, -.26f}, from = {.10f, .16f, .25f, .30f, .38f, .40f};
        for (int k = 0; k < turn.length; k++) {
            float reach = m * (k < 2 ? .36f : k < 4 ? .44f : .47f);
            feather(p, m / 2, m * from[k], UP + turn[k] + p.range(-.06f, .06f), reach, p.range(-.45f, .45f), 8,
                    m * .118f, .40f, new Form(.55f, .85f, .10f, 9, .5f, .0004f, .02f), .03f + .016f * k,
                    0x3F6E27, 0x5E8C34);
        }
    }

    private static void kapok(Painting p) {
        Form  form = new Form(1.05f, .62f, .10f, 13, .4f, .0004f, .02f);
        float m = p.metres;
        twig(p, m / 2, 0, UP, m * .48f, .014f, 0x74805A, .02f);
        float[] turn = {1.30f, -1.25f, .62f, -.66f, .02f}, from = {.14f, .20f, .34f, .38f, .47f}, reach = {.24f, .24f, .24f, .24f, .22f};
        for (int k = 0; k < turn.length; k++) {
            float a = UP + turn[k], x = m / 2 + m * reach[k] * cos(a), y = m * from[k] + m * reach[k] * sin(a);
            twig(p, m / 2, m * from[k], a, m * reach[k], .005f, 0x9AA860, .03f + .018f * k);
            for (int j = 0; j < 7; j++) {
                float t = j - 3, length = m * (.235f - .020f * Math.abs(t)) * p.range(.94f, 1.05f);
                leaf(p, x, y, a + t * .56f + p.range(-.06f, .06f), length, length * .27f, p.range(-.10f, .10f), form,
                        .034f + .018f * k + .0016f * (3 - Math.abs(t)),
                        p.vary(Painting.mix(0x3E7328, 0x5F9136, k / 4f), .07f, .03f), 0xC2D486);
            }
        }
    }

    private static void mango(Painting p) {
        Form  form = new Form(.60f, .95f, .13f, 20, .28f, .0005f, .05f);
        float m = p.metres;
        twig(p, m / 2, 0, UP, m * .57f, .011f, 0x67573D, .02f);
        int count = 17;
        for (int k = 0; k < count; k++) {
            float s = k / (count - 1f), side = k % 2 == 0 ? 1 : -1;
            float a = UP + side * (1.85f - 1.70f * s) + p.range(-.14f, .14f);
            float length = m * (.44f - .08f * s) * p.range(.9f, 1.08f);
            float young = Noise.smooth(.62f, .92f, s);
            int   colour = Painting.mix(p.pick(0x2F5A22, 0x3B6A28, 0x44752B), p.pick(0xB04A32, 0xC46A44, 0x9C3A34), young);
            leaf(p, m / 2, m * (.20f + .38f * s), a, length, length * .21f, side * p.range(-.25f, .10f), form,
                    .03f + .008f * k, p.vary(colour, .08f, .04f), Painting.mix(0xBCCB7C, 0xE8A880, young));
        }
    }

    private static void heart(Painting p) {
        Form  form = new Form(.30f, .80f, .11f, 8, .75f, .0016f, .04f);
        float m = p.metres;
        twig(p, m / 2, 0, UP, m * .55f, .014f, 0x7C7A48, .02f);
        float[] turn = {1.28f, -1.22f, .60f, -.66f, .02f}, from = {.15f, .21f, .36f, .41f, .54f}, size = {.33f, .34f, .34f, .33f, .33f};
        for (int k = 0; k < turn.length; k++) {
            float length = m * size[k];
            stalked(p, m / 2, m * from[k], UP + turn[k], m * (k == 4 ? .05f : .14f), length, length * .88f, form, .03f + .020f * k,
                    p.vary(Painting.mix(0x3C6E2A, 0x6FA03E, k / 4f), .06f, .03f), 0xCFDD8E);
        }
    }

    private static void cecropia(Painting p) {
        Form  form = new Form(1.0f, .42f, .03f, 16, .45f, .0014f, .05f);
        float m = p.metres;
        twig(p, m / 2, 0, UP, m * .41f, .022f, 0x8C8872, .02f);
        float[] turn = {1.12f, -1.10f, .02f}, from = {.20f, .26f, .41f}, reach = {.24f, .23f, .25f};
        for (int k = 0; k < turn.length; k++) {
            float a = UP + turn[k], x = m / 2 + m * reach[k] * cos(a), y = m * from[k] + m * reach[k] * sin(a);
            twig(p, m / 2, m * from[k], a, m * reach[k], .010f, 0xA8A070, .03f + .03f * k);
            int colour = p.vary(Painting.mix(0x3A6A34, 0x5C8E40, k / 2f), .05f, .03f), lobes = 9;
            for (int j = 0; j < lobes; j++) {
                float t = j - (lobes - 1) / 2f, length = m * (.27f - .013f * Math.abs(t)) * p.range(.94f, 1.04f);
                leaf(p, x, y, a + t * .66f, length, length * .37f, p.range(-.06f, .06f), form,
                        .035f + .03f * k + .0012f * (j % 2), p.vary(colour, .035f, .015f), 0xD3DDA4);
            }
            // the lobes meet round the stalk
            float z = .034f + .03f * k;
            p.around(x, y, m * .052f, (i, dx, dy) -> p.put(i, z, colour));
        }
    }

    private static void rainTree(Painting p) {
        float m = p.metres;
        twig(p, m / 2, 0, UP, m * .42f, .008f, 0x6A5C46, .02f);
        float[] turn = {1.15f, -1.15f, .50f, -.52f, 0}, from = {.16f, .21f, .33f, .37f, .42f};
        Form    form = new Form(.45f, .45f, .02f, 5, .4f, .0001f, .01f);
        for (int k = 0; k < turn.length; k++) {
            float a = UP + turn[k], x = m / 2, y = m * from[k], bend = p.range(-.3f, .3f);
            int   pairs = 5;
            float step = m * (k < 2 ? .29f : .33f) / pairs;
            for (int j = 0; j < pairs; j++) {
                twig(p, x, y, a, step * 1.1f, .0032f, 0x8A9650, .03f + .012f * k);
                x += step * cos(a);
                y += step * sin(a);
                a += bend / pairs;
                float reach = m * (.11f + .020f * j);
                for (int side = -1; side <= 1; side += 2) {
                    feather(p, x, y, a + side * (1.15f - .12f * j), reach, -side * .3f, 9, m * .031f, .48f, form,
                            .034f + .012f * k + .001f * j, 0x48782C, 0x7CA444);
                }
            }
        }
    }

    private static void palm(Painting p) {
        float m = p.metres, x = m * .5f, y = 0, a = UP + .16f, bend = -.34f;
        int   pairs = 44;
        float step = m * .80f / pairs;
        for (int k = 0; k < pairs; k++) {
            float s = k / (pairs - 1f);
            Strokes.blade(p, x, y, a, step * 1.3f, .017f * (1 - .8f * s), 0, .09f, .09f, 0, 0, 0, 0xA6AA62, 0xA6AA62);
            float length = m * .43f * (float) Math.pow(Math.sin(Math.PI * (.12f + .80f * s)), .65);
            for (int side = -1; side <= 1 && k > 2; side += 2) {
                float out = a + side * (1.18f - .72f * s) + p.range(-.05f, .05f);
                int   colour = p.vary(Painting.mix(0x35642A, 0x6A9A3C, .25f + .5f * s), .12f, .03f);
                float z = .07f + p.range(-.02f, .015f);
                // folded along its middle, and hanging towards its tip
                Strokes.blade(p, x, y, out, length, m * .019f, -side * p.range(.15f, .5f), z, z - .035f, .01f, -.005f, 1,
                        colour, Painting.mix(colour, p.chance(.12) ? 0xA8904C : 0x9CBC50, .35f));
            }
            x += step * cos(a);
            y += step * sin(a);
            a += bend / pairs;
        }
    }

    private static float cos(float a) { return (float) Math.cos(a); }
    private static float sin(float a) { return (float) Math.sin(a); }
}
