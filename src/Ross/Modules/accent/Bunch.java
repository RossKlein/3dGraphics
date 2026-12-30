package Ross.Modules.accent;

import Ross.Modules.texture.Painting;
import Ross.Modules.tree.Foliage;

/** Ways of setting leaves on a {@link Picture}. */
final class Bunch {

    static final float UP = (float) Math.PI / 2;

    /** Lays one leaf, or whatever is wanted there. */
    interface Leaf {
        /**
         * @param x       of its foot, metres, as is {@code y}
         * @param heading radians, the way it grows
         * @param z       height to lay it at
         * @param share   0 for the first and 1 for the last: from the rim to the middle, or from the foot of a stem to its tip
         */
        void lay(Painting p, float x, float y, float heading, float z, float share);
    }

    private Bunch() { }

    /**
     * Leaves all over a disc, growing outward, those of the middle over the others: for {@link Maker#dome}.
     *
     * @param length metres of a leaf, for all of them to stay on the canvas
     */
    static void round(Painting p, int count, float length, Leaf leaf) {
        float m = p.metres, most = m / 2 - length * .62f - 2 * p.texel(), begin = p.angle();
        for (int k = 0; k < count; k++) {
            float s = (k + .5f) / count, r = most * (float) Math.sqrt(1 - s), a = begin + 2.39996f * k;
            float heading = a + p.range(-.7f, .7f), back = length * .45f;
            leaf.lay(p, m / 2 + r * cos(a) - back * cos(heading), m / 2 + r * sin(a) - back * sin(heading), heading, .02f + .12f * s, s);
        }
    }

    /**
     * A stem from the middle of the lower edge with leaves by turns at both sides and one at its tip: for {@link Maker#frond}.
     *
     * @param reach metres that the stem is long
     * @param thick metres across it
     * @param wide  radians between the lowest leaves and the stem; those higher up are closer to it
     */
    static void stem(Painting p, int leaves, float reach, float thick, int colour, float wide, float bend, Leaf leaf) {
        float x = p.metres / 2, y = 0, a = UP - bend / 2, step = reach / leaves;
        for (int k = 0; k <= leaves; k++) {
            float s = k / (float) leaves;
            if (k > 0) leaf.lay(p, x, y, k == leaves ? a : a + (k % 2 == 0 ? 1 : -1) * wide * (1 - .55f * s) + p.range(-.12f, .12f), .03f + .004f * k, s);
            if (k == leaves) return;
            Foliage.twig(p, x, y, a, step * 1.15f, thick * (1 - .6f * s), colour, .028f + .004f * k);
            x += step * cos(a);
            y += step * sin(a);
            a += bend / leaves;
        }
    }

    static float cos(float a) { return (float) Math.cos(a); }
    static float sin(float a) { return (float) Math.sin(a); }
}
