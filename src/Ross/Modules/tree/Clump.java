package Ross.Modules.tree;

import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Strokes;

import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/**
 * A bunch of leaves in one picture: many copies of a {@link Spray}, each turned, tilted, sized and tinted its own way,
 * laid from the back of the bunch to its front. Most of a crown is made of these; single sprays are for saplings and the
 * ground.
 *
 * <p>There are two sorts. A round one is seen from its front and fills the crown; the end of a branch grows upward from the
 * middle of the lower edge and makes the crown's outline.
 */
public final class Clump {

    /** Different sprays that the copies are taken from. */
    private static final int SPRAYS = 3;

    /** Metres across a bunch, to a metre of its spray. */
    private static final float SPREAD = 2.3f;

    /** Metres that a picture of strands covers. */
    static final float STRANDS = 4;
    /**
     * Metres of one strand, which is cut into so many parts that stand side by side in the picture, its upper end first; and how many strands
     * there are, one behind the other. Every part is as high as the picture and a column wide.
     */
    static final float STRAND = 8;
    static final int   PARTS = Math.round(STRAND / STRANDS), DIFFERENT = 2, COLUMNS = PARTS * DIFFERENT;

    /** Metres from one spray of a strand to the next in each of its layers, which lie over each other, and how large they are. */
    private static final float STRAND_STEP = .42f, STRAND_SIZE = .84f;
    private static final int   STRAND_LAYERS = 2;
    /** Share of its sprays that have red young leaves; on all of them, a strand looks like a garland. */
    private static final float YOUNG = .3f;
    /** How light a red leaf is made that is to be green, with its red and its green exchanged, and how much of its blue is left. */
    private static final float GROWN = .66f, BLUE = .55f;
    /** Metres from its lower end over which a strand gets thinner, and how thin. */
    private static final float THINNING = 2.2f, THIN = .55f;

    private Clump() { }

    /** Metres that the picture of a bunch covers. */
    public static float metres(Spray spray) { return SPREAD * spray.metres; }

    /**
     * @param end    whether it is the end of a branch, not a round one
     * @param texels across the picture, twice as many as it is to be kept with
     * @param seed   another gives another bunch of the same leaves
     */
    public static Painting paint(Spray spray, boolean end, int texels, int seed) {
        Painting[] sprays = new Painting[SPRAYS];
        IntStream.range(0, SPRAYS).parallel().forEach(i -> {
            sprays[i] = new Painting(texels / 2, spray.metres, Noise.hash(seed, i, 53), false);
            spray.paint(sprays[i]);
        });
        Painting p = new Painting(texels, metres(spray), seed, false);
        Arrays.fill(p.height, Spray.NOTHING);

        if (end) end(p, sprays, spray.metres);
        else round(p, sprays, spray.metres);
        return p;
    }

    /**
     * Strands of many sprays one below the other, so that a single strip of mesh is a whole one. Up in the picture is down
     * the strand. A shorter strand is the lower end of one.
     */
    static Painting strands(Spray spray, int texels, int seed) {
        Painting[] sprays = new Painting[SPRAYS];
        for (int i = 0; i < SPRAYS; i++) {
            sprays[i] = new Painting(texels / 4, spray.metres, Noise.hash(seed, i, 53), false);
            spray.paint(sprays[i]);
        }
        Painting p = new Painting(texels, STRANDS, seed, false);
        Arrays.fill(p.height, Spray.NOTHING);
        for (int column = 0; column < COLUMNS; column++) {
            // the parts of a strand have the same dice, so that what is cut in one goes on in the next
            strand(p, sprays, spray.metres, column, new SplittableRandom(seed * 31L + column / PARTS), column % PARTS * STRANDS);
        }
        return p;
    }

    /** @param above metres of the strand that come before this part */
    private static void strand(Painting p, Painting[] sprays, float m, int column, SplittableRandom dice, float above) {
        float wide = STRANDS / COLUMNS, left = column * wide, up = (float) Math.PI / 2, first = (float) dice.nextDouble(2 * Math.PI);
        for (float down = 0; down < STRAND - .5f; down += .1f) {
            if (down < above - .2f || down > above + STRANDS) continue;
            Strokes.blade(p, left + wide / 2 + swing(down, first), down - above, up, .13f, .007f, 0, .02f, .02f, 0, 0, 0, 0x54483A, 0x5E5240);
        }
        for (int layer = 0; layer < STRAND_LAYERS; layer++) {
            int side = 1;
            for (float down = -.6f + layer * STRAND_STEP / STRAND_LAYERS; ; down += STRAND_STEP * (float) dice.nextDouble(.6, 1.35), side = -side) {
                float thin = 1 - (1 - THIN) * Noise.smooth(STRAND - THINNING, STRAND, down), grow = STRAND_SIZE * thin * (float) dice.nextDouble(.72, 1.12);
                float out  = side * (float) dice.nextDouble(.02, .38), off = (float) dice.nextDouble(-.05, .05);
                float light = (.76f + .24f * layer) * (float) dice.nextDouble(.9, 1.08), warm = (float) dice.nextDouble(-.05, .07);
                int   which = dice.nextInt(SPRAYS);
                boolean mirrored = dice.nextBoolean(), young = dice.nextDouble() < YOUNG;
                if (down + grow * m > STRAND - .03f) break;
                if (down > above + STRANDS || down + 1.2f * grow * m < above) continue;
                lay(p, sprays[which], left + wide / 2 + swing(down, first) + off, down - above, up + out, grow, 1, mirrored,
                        layer * .13f + .02f * (down / STRAND), light, warm, left, left + wide, young);
            }
        }
    }

    /** Metres to the side that a strand is so far down. */
    private static float swing(float down, float first) { return .035f * (float) Math.sin(1.3f * down + first); }


    /**
     * Rings from the back to the front. The further forward, the less a copy points outward: the last ones start beyond the
     * middle and lie across it.
     */
    private static void round(Painting p, Painting[] sprays, float m) {
        int[]   copies = {11, 10, 8, 5, 3};
        float[] from   = {.27f, .14f, -.06f, -.24f, -.40f}, flat = {.95f, .88f, .80f, .74f, .80f}, size = {.86f, .84f, .80f, .74f, .72f};
        float[] light  = {.66f, .74f, .84f, .94f, 1.02f};
        // none is quite round
        float   middle = p.metres / 2, lean = p.angle(), oval = p.range(.08f, .18f);
        for (int ring = 0; ring < copies.length; ring++) {
            float first = p.angle();
            for (int k = 0; k < copies[ring]; k++) {
                float a    = first + (k + p.range(-.32f, .32f)) * 2 * (float) Math.PI / copies[ring];
                float out  = m * (from[ring] + p.range(-.09f, .09f));
                float grow = size[ring] * p.range(.80f, 1.10f) * (1 + oval * (float) Math.cos(2 * (a - lean)));
                lay(p, sprays[p.random.nextInt(SPRAYS)], middle + out * (float) Math.cos(a), middle + out * (float) Math.sin(a),
                        a + p.range(-.45f, .45f), grow, flat[ring] * p.range(.85f, 1.05f), p.chance(.5),
                        ring * .12f + k * .006f, light[ring] * p.range(.90f, 1.08f), p.range(-.05f, .07f));
            }
        }
    }

    /** Up a bending branch, sprays to both sides, in layers from the back to the front. */
    private static void end(Painting p, Painting[] sprays, float m) {
        float up = (float) Math.PI / 2, bend = p.range(-.35f, .35f), long1 = 1.38f * m;
        int   layers = 3, steps = 9;
        for (int layer = 0; layer < layers; layer++) {
            float x = p.metres / 2, y = 0, a = up - bend / 2;
            for (int k = 0; k < steps; k++) {
                float s = k / (steps - 1f), side = (k + layer) % 2 == 0 ? 1 : -1;
                if (layer == 1) {
                    Strokes.blade(p, x, y, a, long1 / steps * 1.2f, m * (.030f - .020f * s), 0, .12f, .12f, 0, 0, 0, 0x54483A, 0x5E5240);
                }
                x += long1 / steps * (float) Math.cos(a);
                y += long1 / steps * (float) Math.sin(a);
                a += bend / steps;
                if (k < 2) continue;    // the bare foot of the branch
                float out = a + side * (1.15f - .85f * s) * p.range(.75f, 1.15f) * (layer == 2 ? .7f : 1);
                lay(p, sprays[p.random.nextInt(SPRAYS)], x, y, out, (.70f + .42f * (float) Math.sin(Math.PI * s) - .08f * layer) * p.range(.85f, 1.05f),
                        p.range(.78f, 1f), p.chance(.5), layer * .13f + (layer == 1 ? -.02f : 0) + k * .008f,
                        (.68f + .15f * layer + .10f * s) * p.range(.92f, 1.06f), p.range(-.05f, .07f));
            }
        }
    }

    /**
     * Lays one copy, whose twig starts at {@code x}, {@code y} and grows along {@code heading}.
     *
     * @param tilt  share of its length that is seen
     * @param z     metres that it lies before the back of the bunch
     * @param light its colours are multiplied by: the inside of a bunch is dark
     * @param warm  towards yellow, or away from it if negative
     */
    private static void lay(Painting p, Painting spray, float x, float y, float heading, float grow, float tilt,
                            boolean mirrored, float z, float light, float warm) {
        lay(p, spray, x, y, heading, grow, tilt, mirrored, z, light, warm, 0, p.metres, true);
    }

    /**
     * @param left  metres from which on it is laid, up to {@code right}; what reaches over that is cut off
     * @param young whether leaves that are red stay so; otherwise they are green like the others
     */
    private static void lay(Painting p, Painting spray, float x, float y, float heading, float grow, float tilt,
                            boolean mirrored, float z, float light, float warm, float left, float right, boolean young) {
        float ex = (float) Math.cos(heading), ey = (float) Math.sin(heading), m = spray.metres;
        float long1 = m * grow * tilt, wide = m * grow, texel = spray.texel();
        p.around(x + ex * long1 / 2, y + ey * long1 / 2, .5f * (float) Math.sqrt(long1 * long1 + wide * wide), (i, dx, dy) -> {
            float px = dx + ex * long1 / 2, py = dy + ey * long1 / 2;
            if (x + px < left || x + px >= right) return;
            float along = (px * ex + py * ey) / (grow * tilt), across = (py * ex - px * ey) / grow;
            if (mirrored) across = -across;
            int sx = Noise.floor((across + m / 2) / texel), sy = Noise.floor(along / texel);
            if (sx < 0 || sy < 0 || sx >= spray.texels || sy >= spray.texels) return;
            int from = sy * spray.texels + sx;
            if (spray.height[from] == Spray.NOTHING) return;
            // the ends hang back, deeper into the bunch
            float high = z + spray.height[from] - .10f * along * along / m;
            // where its twig comes out from among the others it is darker
            float here = light * (.72f + .28f * Noise.smooth(0, .45f * m, along));
            float red = spray.red[from], green = spray.green[from], blue = spray.blue[from];
            if (!young && red > green) {
                float grown = GROWN * red;
                red   = GROWN * green;
                green = grown;
            }
            p.put(i, high, Painting.rgb(red * here * (1 + warm), green * here, blue * here * (1 - warm)));
        });
    }
}
