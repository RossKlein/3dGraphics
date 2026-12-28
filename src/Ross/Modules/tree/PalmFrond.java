package Ross.Modules.tree;

import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Strokes;

/**
 * Paints a whole frond of a palm, seen from above, its rib straight up the middle of the picture. A frond is far longer than wide, so the
 * picture shows it {@link Look#slim} times as wide as it is. Below the frond are two patches without holes, for what is round: the skin of
 * the stalk at the left, that of a nut at the right.
 */
final class PalmFrond {

    /** Up to which share of the picture the patches reach, and from which on there is the frond. */
    static final float SKINS = .12f, BLADE = .14f;
    /** Up to where the rib reaches; the last leaflets go on beyond it. */
    private static final float TIP = .92f;

    /**
     * What a frond looks like. Lengths are shares of the height of the picture.
     *
     * @param slim    times as long as the picture is wide in truth
     * @param pairs   of leaflets
     * @param longest leaflet, and {@code wide} how wide they are
     * @param low     radians between the rib and the lowest leaflets, and {@code high} the topmost
     * @param curl    radians that a leaflet bends towards the tip of the frond
     * @param dry     share of the leaflets with a yellow tip
     */
    record Look(float slim, int pairs, float longest, float wide, float low, float high, float curl, int dark, int bright, int rib, float dry) { }

    /** Long, dense and dark, with a pale rib and broad leaflets. */
    static final Look COCONUT = new Look(2.0f, 66, .236f, .0112f, 1.20f, .42f, .30f, 0x35642A, 0x77993E, 0xB4AE62, .12f);
    /** Fewer leaflets with air between, fresh green on a golden rib. */
    static final Look CANE    = new Look(1.75f, 44, .272f, .0135f, 1.05f, .42f, .40f, 0x2F6A28, 0x74A63C, 0xD0B648, .22f);

    private static final float UP = (float) Math.PI / 2;

    private PalmFrond() { }

    static Look look(Spray frond) { return frond == Spray.COCONUT_FROND ? COCONUT : CANE; }

    static void paint(Painting p, Look look) {
        skins(p, look);
        float m = p.metres, foot = BLADE * m, length = (TIP - BLADE) * m;
        Strokes.blade(p, m / 2, foot, UP, length, .011f * look.slim * m, 0, .13f, .10f, 0, -.004f, .85f, look.rib, Painting.mix(look.rib, look.bright, .6f));
        for (int k = 0; k < look.pairs; k++) {
            float s = (k + .5f) / look.pairs, y = foot + s * length;
            for (int side = -1; side <= 1; side += 2) {
                if (p.chance(.015)) continue;
                float out  = look.low + (look.high - look.low) * (float) Math.pow(s, .8) + p.range(-.05f, .05f);
                float size = look.longest * (float) Math.pow(Math.sin(Math.PI * (.10 + .80 * s)), .6) * p.range(.92f, 1.05f);
                // drawn out sideways as the whole picture is: that turns a leaflet, and makes it longer and narrower
                float dx = look.slim * (float) Math.sin(out), dy = (float) Math.cos(out), drawn = (float) Math.sqrt(dx * dx + dy * dy);
                int   colour = p.vary(Painting.mix(look.dark, look.bright, .20f + .55f * s), .13f, .03f);
                int   tip    = p.chance(look.dry) ? p.pick(0xB9AE48, 0xA88C46) : Painting.mix(colour, look.bright, .5f);
                float z = .07f + p.range(-.02f, .015f);
                Strokes.blade(p, m / 2, y, (float) Math.atan2(dy, side * dx), size * m * drawn, look.wide * m * look.slim / drawn * (1 - .35f * s),
                        side * look.curl * p.range(.5f, 1.2f), z, z - .035f, .01f, -.005f, 1, colour, tip);
            }
        }
    }

    private static void skins(Painting p, Look look) {
        int stalk = p.next(), nut = p.next();
        p.everywhere((i, u, v) -> {
            if (v > SKINS) return;
            float n = u < .5f ? Noise.fbm(u, v, 48, 5, 4, .6f, stalk) : Noise.fbm(u, v, 14, 14, 4, .6f, nut);
            int   c = u < .5f ? Painting.mix(Painting.mix(look.rib, look.bright, .25f), look.dark, .25f + .5f * n)
                              : Painting.mix(0x6F8A34, 0xA88A3E, .35f + .9f * n);
            p.put(i, .02f + .002f * n, c);
        });
    }
}
