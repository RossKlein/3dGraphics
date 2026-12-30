package Ross.Modules.space;

import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Rows;

import java.nio.ByteBuffer;

/**
 * Paints a map of Neptune, as there is no true one of all of it: only one probe has ever gone by. Deep blue with faint bands, thin white clouds that
 * the wind has drawn out, and the dark spot that the probe saw.
 */
public final class NeptunePainter {

    public static final int WIDTH = 2048, HEIGHT = 1024;

    // ---- To tune ----
    /** The colours that it goes between, gamma-encoded. */
    private static final int   DEEP = 0x2B4FB0, PALE = 0x79A4EA, CLOUD = 0xEAF2FF;
    /** Degrees north and east of the middle of the spot, and how far it reaches to each side and up and down. */
    static final double        SPOT_NORTH = -20, SPOT_EAST = 0;
    private static final float SPOT_WIDE = 17, SPOT_HIGH = 7.5f, SPOT_DARK = .55f;
    /** Degrees north of the belts that have clouds, and how far those reach. */
    private static final float[] BELTS = {-68, -43, -29, 27, 44};
    private static final float   BELT_WIDE = 6;

    private NeptunePainter() { }

    /** Red, green and blue of each pixel into {@code to}, from 180 degrees west to 180 east and from the north pole to the south pole. */
    public static void paint(ByteBuffer to) {
        Rows.each(HEIGHT, y -> {
            for (int x = 0; x < WIDTH; x++) {
                int colour = colour((x + .5f) / WIDTH, (y + .5f) / HEIGHT), at = (y * WIDTH + x) * 3;
                to.put(at, (byte) (colour >> 16)).put(at + 1, (byte) (colour >> 8)).put(at + 2, (byte) colour);
            }
        });
    }

    private static int colour(float u, float v) {
        float north = 90 - 180 * v, east = 360 * u - 180;
        // Noise is drawn together towards the poles, so there is none there.
        float free  = Noise.smooth(88, 62, Math.abs(north));
        float waves = .010f * free * Noise.fbm(u, v, 5, 9, 4, .5f, 5);

        float bands = Noise.fbm(.5f, v + waves, 1, 9, 3, .6f, 11);                    // the same all the way round but for the waves
        float fine  = free * Noise.fbm(u, v + waves, 4, 46, 4, .55f, 23);
        float pale  = .42f + .55f * bands + .20f * fine;

        // As the spot is round on the ball, and the wind flows round it.
        float across = (float) ((east - SPOT_EAST) * Math.cos(Math.toRadians(SPOT_NORTH))) / SPOT_WIDE, up = (float) (north - SPOT_NORTH) / SPOT_HIGH;
        float off    = (float) Math.sqrt(across * across + up * up) + .10f * Noise.fbm(u, v, 24, 24, 3, .5f, 41);
        pale -= SPOT_DARK * Noise.smooth(1.15f, .55f, off);
        pale += .16f * Noise.smooth(1.05f, 1.25f, off) * Noise.smooth(1.7f, 1.3f, off);

        float clouds = 0;
        for (float belt : BELTS) {
            float away = (north - belt) / BELT_WIDE;
            clouds = Math.max(clouds, (float) Math.exp(-away * away));
        }
        float drawn = Noise.fbm(u, v + 1.6f * waves, 7, 88, 4, .58f, 37), where = Noise.fbm(u, v, 3, 5, 2, .5f, 53);
        clouds *= free * Noise.smooth(.10f, .55f, drawn + .5f * where);
        // The bright one along the lower edge of the spot.
        float under = (float) Math.exp(-Math.pow((off - 1.12) / .13, 2)) * Noise.smooth(-.15f, -.8f, up) * Noise.smooth(1.1f, .2f, Math.abs(across));
        clouds = Math.min(1, Math.max(.75f * clouds, .95f * under * (.65f + .8f * Noise.fbm(u, v, 30, 90, 3, .6f, 61))));

        return mixed(mixed(DEEP, PALE, pale), CLOUD, clouds);
    }

    private static int mixed(int from, int to, float share) {
        float s = Math.max(0, Math.min(1, share));
        int   r = Math.round((from >> 16 & 255) * (1 - s) + (to >> 16 & 255) * s);
        int   g = Math.round((from >> 8 & 255) * (1 - s) + (to >> 8 & 255) * s);
        int   b = Math.round((from & 255) * (1 - s) + (to & 255) * s);
        return r << 16 | g << 8 | b;
    }
}
