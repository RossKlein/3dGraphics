package Ross.Modules.texture;

/** Broad leaves, fern fronds and cushions of moss. */
public final class Leaves {

    /** The outline of a leaf. */
    public enum Shape {
        /** long, pointed at both ends */
        LANCE,
        /** egg-shaped with a short point */
        OVAL,
        /** broad at the stalk, which sits in a notch */
        HEART,
        /** with lobes along both sides */
        LOBED
    }

    private Leaves() { }

    /**
     * One leaf.
     *
     * @param width    metres at its widest
     * @param z        height of its middle
     * @param pitch    height that its tip stands above its stalk end
     * @param cup      height of its edges above its midrib
     * @param rot      share of it that has been eaten away, 0 to about .4
     * @param vein     colour of the ribs
     */
    public static void leaf(Painting p, float x, float y, float heading, float length, float width, Shape shape,
                            float z, float pitch, float cup, float rot, int colour, int vein) {
        float ex = (float) Math.cos(heading), ey = (float) Math.sin(heading);
        int   holes = p.next(), blotch = p.next();
        int   spots = p.cells(.012f), patches = p.cells(.03f);
        float skew = p.range(-.12f, .12f);
        float edge = p.range(.82f, 1.08f);
        p.around(x, y, .56f * Math.max(length, width), (i, dx, dy) -> {
            float s = (dx * ex + dy * ey) / length + .5f;
            if (s < 0 || s > 1) return;
            // the midrib is seldom straight
            float t = (dy * ex - dx * ey) / (.5f * width) - skew * 4 * s * (1 - s) * 2;
            float half = switch (shape) {
                case LANCE -> (float) (Math.pow(Math.sin(Math.PI * Math.pow(s, .8)), .9));
                case OVAL  -> (float) Math.sqrt(Math.max(0, 1 - (2 * s - 1) * (2 * s - 1))) * (s > .85f ? (1 - s) / .15f * .4f + .6f : 1);
                case HEART -> (float) Math.sqrt(Math.max(0, Math.sin(Math.PI * Math.min(1, s * .85f + .15f))))
                        * (1 - .55f * s * s) * (s < .12f ? .3f + s * 6 : 1);
                case LOBED -> (float) Math.sin(Math.PI * s) * (.72f + .28f * (float) Math.abs(Math.sin(s * 11)));
            };
            half *= t > 0 ? 1 : edge;
            float across = Math.abs(t);
            if (across > half || half <= 0) return;
            float u = (i % p.texels) / (float) p.texels, v = (i / p.texels) / (float) p.texels;
            if (rot > 0 && Noise.fbm(u, v, spots, spots, 3, .7f, holes) > .62f - 1.2f * rot) return;
            float rim  = across / half;
            float high = z + pitch * (s - .5f) + cup * rim * rim * half;
            int   c = Painting.mix(colour, vein, .5f * Math.max(0, 1 - across * width / .004f));
            // side ribs, running forward from the midrib
            float rib = (s * length - across * width * .45f) / .011f;
            if (across > .06f && rib - Math.floor(rib) < .14f) c = Painting.mix(c, vein, .25f);
            float patch = Noise.fbm(u, v, patches, patches, 3, .6f, blotch);
            c = Painting.rgb((c >> 16 & 255) * (1 + .35f * patch), (c >> 8 & 255) * (1 + .3f * patch),
                             (c & 255) * (1 + .2f * patch));
            if (rim > .86f) c = Painting.mix(c, vein, .12f);
            p.put(i, high, c);
        });
    }

    /**
     * A fallen leaf, dry or rotting: curled, ragged at its edge and eaten through.
     *
     * @param curl  height that its sides and ends stand above its middle, or lie below it if negative
     * @param tear  how far its edge is torn, 0 to about .5
     * @param rot   share of it that has been eaten away, 0 to about .4
     * @param vein  colour of the ribs
     */
    public static void dead(Painting p, float x, float y, float heading, float length, float width, Shape shape,
                            float z, float curl, float tear, float rot, int colour, int vein) {
        float ex = (float) Math.cos(heading), ey = (float) Math.sin(heading);
        int   holes = p.next(), blotch = p.next(), ragged = p.next();
        int   spots = p.cells(.012f), patches = p.cells(.028f), bites = p.cells(.016f);
        float skew  = p.range(-.2f, .2f), twist = p.range(-.6f, .6f);
        p.around(x, y, .6f * Math.max(length, width), (i, dx, dy) -> {
            float u = (i % p.texels) / (float) p.texels, v = (i / p.texels) / (float) p.texels;
            float torn = tear * Noise.fbm(u, v, bites, bites, 3, .65f, ragged);
            float s = (dx * ex + dy * ey) / length + .5f + .35f * torn;
            if (s < 0 || s > 1) return;
            float t = (dy * ex - dx * ey) / (.5f * width) - skew * 8 * s * (1 - s);
            float half = switch (shape) {
                case LANCE -> (float) Math.pow(Math.sin(Math.PI * Math.pow(s, .8)), .9);
                case OVAL  -> (float) Math.sqrt(Math.max(0, 1 - (2 * s - 1) * (2 * s - 1)));
                case HEART -> (float) Math.sqrt(Math.max(0, Math.sin(Math.PI * Math.min(1, s * .85f + .15f))))
                        * (1 - .55f * s * s);
                case LOBED -> (float) Math.sin(Math.PI * s) * (.72f + .28f * (float) Math.abs(Math.sin(s * 11)));
            };
            half *= 1 + 1.3f * torn;
            float across = Math.abs(t);
            if (across > half || half <= 0) return;
            float eaten = Noise.fbm(u, v, spots, spots, 3, .7f, holes);
            if (eaten > .62f - 1.2f * rot) return;
            float rim = across / half, end = 2 * s - 1;
            // one side rolls up further than the other
            float high = z + curl * (rim * rim * (1 + (t > 0 ? twist : -twist)) * half + .7f * end * end * end * end)
                    + .0012f * Math.max(0, 1 - across * width / .006f);
            int   c = Painting.mix(colour, vein, .45f * Math.max(0, 1 - across * width / .004f));
            float rib = (s * length - across * width * .45f) / .012f;
            if (across > .06f && rib - Math.floor(rib) < .13f) c = Painting.mix(c, vein, .22f);
            float patch = Noise.fbm(u, v, patches, patches, 3, .6f, blotch);
            c = Painting.rgb((c >> 16 & 255) * (1 + .4f * patch), (c >> 8 & 255) * (1 + .4f * patch),
                             (c & 255) * (1 + .36f * patch));
            // the edge and the rims of holes are the oldest
            if (rim > .84f || eaten > .57f - 1.2f * rot) c = Painting.mix(c, 0x2A2018, .22f);
            p.put(i, high, c);
        });
    }

    /** A frond: a curving rib with leaflets on both sides, shorter towards the tip. */
    public static void frond(Painting p, float x, float y, float heading, float length, float curve, float z,
                             int colour, int rib) {
        int   pairs = 11 + p.random.nextInt(5);
        float step  = length / pairs;
        float a     = heading - curve / 2;
        for (int k = 0; k < pairs; k++, a += curve / pairs) {
            float s    = (k + .5f) / pairs;
            float high = z + .02f * (float) Math.sin(Math.PI * s);
            Strokes.blade(p, x, y, a, step * 1.15f, .003f, 0, high + .002f, high + .002f, 0, 0, 0, rib, rib);
            float leaf = length * .2f * (1 - .75f * s) * p.range(.85f, 1.15f);
            for (int side = -1; side <= 1; side += 2) {
                float b = a + side * p.range(.9f, 1.25f);
                leaf(p, x + leaf * .5f * (float) Math.cos(b), y + leaf * .5f * (float) Math.sin(b), b, leaf,
                        step * .95f, Shape.LANCE, high - .002f, -.006f, .003f, 0,
                        p.vary(colour, .08f, .03f), Painting.mix(colour, 0xC8E080, .3f));
            }
            x += step * (float) Math.cos(a);
            y += step * (float) Math.sin(a);
        }
    }

    /**
     * A cushion of moss: a low dome crowded with tiny shoots.
     *
     * @param radius metres
     * @param rise   height of its middle above its rim
     */
    public static void moss(Painting p, float x, float y, float radius, float z, float rise, int dark, int light) {
        int   shoots = (int) (radius * radius / (.0032f * .0032f) * 1.1f);
        float tint   = p.range(0, 1);
        for (int k = 0; k < shoots; k++) {
            float r = radius * (float) Math.sqrt(p.range(0, 1)) * p.range(.8f, 1.15f), a = p.angle();
            float dome = z + rise * (float) Math.sqrt(Math.max(0, 1 - r * r / (radius * radius * 1.35f)));
            float bright = p.range(0, 1);
            int   colour = Painting.mix(dark, light, .55f * bright + .45f * tint);
            float px = x + r * (float) Math.cos(a), py = y + r * (float) Math.sin(a);
            float size = p.range(.0022f, .0045f);
            float top  = dome + p.range(-.002f, .002f);
            p.around(px, py, size, (i, dx, dy) ->
                    p.put(i, top - (dx * dx + dy * dy) / size * .5f, colour));
        }
    }
}
