package Ross.Modules.texture;

/** Long thin things: blades, straws, needles and twigs. */
public final class Strokes {

    private static final int PIECES = 7;

    private Strokes() { }

    /**
     * One blade from its root, curving.
     *
     * @param width  metres at its widest
     * @param curve  radians that its direction turns from root to tip
     * @param low    height of the root
     * @param high   height of the tip
     * @param sag    how much the middle stands above the straight line between them
     * @param fold   height of its edges above its middle, or below it if negative
     * @param taper  0 for a twig, as wide at the end as at the start; 1 for a blade, which ends in a point
     */
    public static void blade(Painting p, float x, float y, float heading, float length, float width, float curve,
                             float low, float high, float sag, float fold, float taper, int root, int tip) {
        float step = length / PIECES;
        for (int k = 0; k < PIECES; k++) {
            float a  = heading + curve * ((k + .5f) / PIECES - .5f);
            float ex = (float) Math.cos(a) * step, ey = (float) Math.sin(a) * step;
            int   piece = k;
            float wide = Math.max(width, p.texel() * 1.3f);
            float ox = x, oy = y;
            p.around(x + ex / 2, y + ey / 2, step / 2 + wide, (i, dx, dy) -> {
                float px = dx + ex / 2, py = dy + ey / 2;
                float t  = (px * ex + py * ey) / (step * step);
                float on = Math.max(0, Math.min(1, t));
                float s  = (piece + on) / PIECES;
                float half = wide * .5f * (1 - taper * s * s) * (1 - taper * .4f * (1 - Math.min(1, s * 6)));
                float qx = px - on * ex, qy = py - on * ey;
                float d2 = qx * qx + qy * qy;
                if (d2 > half * half) return;
                float side   = (px * ey - py * ex) / (step * Math.max(half, 1e-6f));
                float across = Math.min(1, Math.abs(side));
                float z = low + (high - low) * s + sag * 4 * s * (1 - s) + fold * (across - .5f)
                        + .25f * half * (1 - across * across);
                // the two halves of a blade differ a little, and its midrib is pale
                int colour = Painting.mix(root, tip, s);
                if (taper > 0) {
                    float light = side > 0 ? 1.06f : .95f;
                    colour = Painting.rgb((colour >> 16 & 255) * light, (colour >> 8 & 255) * light,
                                          (colour & 255) * light);
                    if (across < .18f && width > .005f) colour = Painting.mix(colour, 0xD8E090, .18f);
                }
                p.put(i, z, colour);
            });
            x += ex;
            y += ey;
        }
    }

    /** A dead twig, lying on whatever is there, with a side shoot or two. */
    public static void twig(Painting p, float x, float y, float length, float width, int colour) {
        float a = p.angle(), bend = p.range(-.7f, .7f);
        float lie = .5f * (p.heightAt(x, y)
                + p.heightAt(x + length * (float) Math.cos(a), y + length * (float) Math.sin(a))) + width;
        blade(p, x, y, a, length, width, bend, lie, lie, width, 0, .25f, colour, p.vary(colour, .2f, .03f));
        int shoots = p.random.nextInt(3);
        for (int k = 0; k < shoots; k++) {
            float along = p.range(.25f, .75f) * length;
            float side  = a + (p.chance(.5) ? 1 : -1) * p.range(.5f, 1.1f);
            blade(p, x + along * (float) Math.cos(a), y + along * (float) Math.sin(a), side, length * p.range(.15f, .35f),
                    width * .55f, p.range(-.5f, .5f), lie, lie - width, 0, 0, .5f, colour, colour);
        }
    }
}
