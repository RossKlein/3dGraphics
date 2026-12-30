package Ross.Modules.tree;

import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Strokes;

/** Leaves, leaflets on a rib and twigs, to be laid on a {@link Painting}: what a {@link Spray} and other pictures of plants are made of. */
public final class Foliage {

    private Foliage() { }

    /**
     * What a leaf looks like.
     *
     * @param foot  how fast it widens from the stalk: the less, the rounder
     * @param head  how fast it narrows towards its tip, the same way
     * @param drip  share of its length that is a narrow tip for water to run off
     * @param pairs of side ribs
     * @param lean  how far those run forward, metres to a metre outward
     * @param quilt metres that it bulges between them
     * @param wave  how much its edge waves
     */
    public record Form(float foot, float head, float drip, int pairs, float lean, float quilt, float wave) {

        /** Half its width at a share of its length, 1 at the widest. */
        float half(float s) {
            float body = s / (1 - .8f * drip), widest = foot / (foot + head), shape = 0;
            if (body < 1) {
                shape = (float) (Math.pow(body / widest, foot) * Math.pow((1 - body) / (1 - widest), head));
            }
            return Math.max(shape, s > .6f ? .20f * (1 - s) / .4f * Math.min(1, drip * 12) : 0);
        }
    }

    /** A leaf on its stalk. */
    public static void stalked(Painting p, float x, float y, float heading, float stalk, float length, float width,
                                Form form, float z, int colour, int vein) {
        twig(p, x, y, heading, stalk * 1.05f, .0055f, Painting.mix(colour, vein, .6f), z - .003f);
        leaf(p, x + stalk * cos(heading), y + stalk * sin(heading), heading, length, width, p.range(-.12f, .12f), form, z, colour, vein);
    }

    /** @param bend how far its middle strays from the straight line between its ends, as a share of its length */
    public static void leaf(Painting p, float x, float y, float heading, float length, float width, float bend, Form form,
                             float z, int colour, int vein) {
        float ex = cos(heading), ey = sin(heading), half = width / 2;
        int   blotch = p.next(), edge = p.next(), f = p.cells(.05f);
        float brown = p.chance(.15) ? p.range(.02f, .09f) : 0, sideLight = p.range(-.05f, .05f);
        float rib = Math.max(.0011f, .012f * length), droop = p.range(.02f, .07f) * length;
        p.around(x + ex * length / 2, y + ey * length / 2, .5f * length + .6f * width + Math.abs(bend) * length, (i, dx, dy) -> {
            float px = dx + ex * length / 2, py = dy + ey * length / 2;
            float s = (px * ex + py * ey) / length;
            if (s <= 0 || s >= 1) return;
            float t = py * ex - px * ey - bend * length * 2 * s * (1 - s);
            float r = Math.abs(t) / half, side = t > 0 ? 1 : -1;
            float wide = form.half(s) * (1 + form.wave * Noise.gradient(s, side * .25f + .5f, 9, 2, edge));
            if (wide <= 0 || r >= wide) return;
            float rim = r / wide;

            // ribs curve forward towards the edge
            float along = form.pairs * (s - form.lean * (r * half + .5f * rim * r * half) / length * 1.6f) + (side > 0 ? .5f : 0);
            float off = Math.abs(along - Noise.floor(along) - .5f) * 2;     // 1 on a rib, 0 half way between two
            float bulge = 1 - off * off * off;
            float u = (i % p.texels) / (float) p.texels, v = (i / p.texels) / (float) p.texels;
            float n = Noise.fbm(u, v, f, f, 4, .6f, blotch);

            float high = z + droop * (s * (1 - s) * 1.6f - .5f * s * s) + .10f * half * rim * (1 - .7f * rim)
                    + form.quilt * bulge * (1 - rim * .5f);
            float middle = Noise.smooth(rib * (1.25f - s), .35f * rib * (1.25f - s), Math.abs(t));
            int   c = Painting.mix(colour, shade(colour, 1.22f), .5f * rim * bulge);
            c = shade(c, 1 + sideLight * side + .30f * n);
            c = Painting.mix(c, vein, .34f * Noise.smooth(.84f, 1f, off) * (1 - .6f * rim));
            c = Painting.mix(c, vein, .85f * middle);
            c = Painting.mix(c, Painting.mix(colour, vein, .5f), .4f * Noise.smooth(.94f, 1f, rim));
            if (brown > 0) c = Painting.mix(c, 0x8A6A34, .8f * Noise.smooth(1 - 2 * brown, 1, Math.max(s, rim * .97f) + .10f * n));
            p.put(i, high + .0008f * middle, c);
        });
    }

    /** A rib with pairs of leaflets, and one at its end. */
    public static void feather(Painting p, float x, float y, float heading, float length, float bend, int pairs, float leaflet,
                                float slim, Form form, float z, int dark, int bright) {
        float a = heading - bend / 2, step = length / (pairs + .5f);
        for (int k = 0; k <= pairs; k++) {
            float s = k / (float) pairs;
            twig(p, x, y, a, step * 1.15f, Math.max(.0014f, .0045f * (1 - .6f * s) * Math.min(1, length * 3)), 0x8E9A54, z + .002f);
            x += step * cos(a);
            y += step * sin(a);
            a += bend / pairs;
            float size = leaflet * (float) (.72 + .38 * Math.sin(Math.PI * (.15 + .75 * s)));
            for (int side = -1; side <= 1; side += 2) {
                float out = k == pairs ? a + side * .32f : a + side * p.range(.95f, 1.2f);
                float l = size * p.range(.9f, 1.08f);
                leaf(p, x, y, out, l, l * slim, side * -.06f, form, z + .001f * (k % 3),
                        p.vary(Painting.mix(dark, bright, .2f + .5f * s), .10f, .03f), 0xB4C878);
            }
        }
    }

    public static void twig(Painting p, float x, float y, float heading, float length, float width, int colour, float z) {
        Strokes.blade(p, x, y, heading, length, width, 0, z, z, 0, 0, 0, colour, Painting.mix(colour, 0x8C9A50, .25f));
    }

    public static int shade(int c, float k) {
        return Painting.rgb((c >> 16 & 255) * k, (c >> 8 & 255) * k, (c & 255) * k);
    }

    private static float cos(float a) { return (float) Math.cos(a); }
    private static float sin(float a) { return (float) Math.sin(a); }
}
