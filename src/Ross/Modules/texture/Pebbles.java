package Ross.Modules.texture;

/** Stones, crumbs, shell bits and pieces of coral, each a rounded body that rests on what is there. */
public final class Pebbles {

    private Pebbles() { }

    /**
     * Height on which a body of about this radius comes to rest: the higher of what is under its middle and the mean of
     * what is under its rim.
     */
    public static float rest(Painting p, float x, float y, float radius) {
        float sum = 0, most = p.heightAt(x, y);
        for (int k = 0; k < 6; k++) {
            float h = p.heightAt(x + .6f * radius * (float) Math.cos(k * 1.047f),
                                 y + .6f * radius * (float) Math.sin(k * 1.047f));
            sum += h;
            most = Math.max(most, h);
        }
        return .5f * (sum / 6 + most);
    }

    /**
     * One stone.
     *
     * @param long_  half its length, metres, and {@code wide} half its width
     * @param thick  metres from its rim to its top
     * @param base   height of its rim
     * @param rough  how far its outline and faces are from smooth, 0 to 1
     * @param grain  how much lighter and darker its grains are, 0 to 1
     * @param vein   colour of a band through it, or -1 for none
     */
    public static void stone(Painting p, float x, float y, float long_, float wide, float turn, float thick,
                             float base, float rough, float grain, int colour, int vein) {
        float ex = (float) Math.cos(turn), ey = (float) Math.sin(turn);
        int   seed = p.next(), speck = p.next();
        float[] wave = new float[3], phase = new float[3];
        for (int k = 0; k < 3; k++) {
            wave[k]  = rough * p.range(0, .13f) / (k + 1) * 1.6f;
            phase[k] = p.angle();
        }
        float tiltX = p.range(-.35f, .35f) * thick, tiltY = p.range(-.35f, .35f) * thick;
        float band = p.range(-.4f, .4f), square = p.range(2, 2.7f);
        p.around(x, y, long_ * 1.3f, (i, dx, dy) -> {
            float a = (dx * ex + dy * ey) / long_, b = (dy * ex - dx * ey) / wide;
            float d = (float) Math.pow(Math.pow(Math.abs(a), square) + Math.pow(Math.abs(b), square), 1 / square);
            if (d > 1.3f) return;
            float angle = (float) Math.atan2(b, a);
            for (int k = 0; k < 3; k++) d *= 1 + wave[k] * (float) Math.sin((k + 2) * angle + phase[k]);
            if (d >= 1) return;
            int   tx = i % p.texels, ty = i / p.texels;
            float u = tx / (float) p.texels, v = ty / (float) p.texels;
            float dome = (float) Math.sqrt(1 - d * d);
            float lump = rough * Noise.fbm(u, v, p.cells(.02f), p.cells(.02f), 3, .6f, seed);
            float z = base + thick * (.25f + .75f * dome + .4f * lump) + (tiltX * a + tiltY * b);
            float g = Noise.unit(tx >> 2, ty >> 2, speck) - .5f;
            float k = 1 + grain * g + .25f * grain * Noise.fbm(u, v, p.cells(.04f), p.cells(.04f), 3, .65f, speck);
            int   c = Painting.rgb((colour >> 16 & 255) * k, (colour >> 8 & 255) * k, (colour & 255) * k);
            if (vein >= 0 && Math.abs(b - band + .25f * lump) < .09f) c = Painting.mix(c, vein, .7f);
            p.put(i, z, c);
        });
    }

    /** A branch of broken coral: a short thick stick with stubs, pitted all over. */
    public static void coral(Painting p, float x, float y, float length, float thick, int colour) {
        float a = p.angle(), bend = p.range(-1f, 1f);
        float base = rest(p, x, y, length / 2);
        Strokes.blade(p, x, y, a, length, thick, bend, base + thick * .4f, base + thick * .4f, thick * .2f,
                -thick * .5f, 0, colour, p.vary(colour, .1f, .03f));
        int stubs = 1 + p.random.nextInt(3);
        for (int k = 0; k < stubs; k++) {
            float along = p.range(.15f, .85f) * length;
            float side  = a + (p.chance(.5) ? 1 : -1) * p.range(.6f, 1.3f);
            Strokes.blade(p, x + along * (float) Math.cos(a), y + along * (float) Math.sin(a), side,
                    length * p.range(.2f, .5f), thick * .7f, p.range(-.5f, .5f), base + thick * .35f,
                    base + thick * .3f, 0, -thick * .35f, 0, colour, Painting.mix(colour, 0xFFF0E0, .2f));
        }
        // the pores, a colour and a small pit
        int pores = (int) (length * thick / (.006f * .006f) * .2f);
        for (int k = 0; k < pores; k++) {
            float along = p.range(0, length);
            float px = x + along * (float) Math.cos(a) + p.range(-thick, thick) / 3;
            float py = y + along * (float) Math.sin(a) + p.range(-thick, thick) / 3;
            p.around(px, py, .0018f, (i, dx, dy) -> {
                if (p.height[i] < base) return;
                p.height[i] -= .0015f;
                p.paint(i, Painting.mix(colour, 0x70303A, .5f), .6f);
            });
        }
    }
}
