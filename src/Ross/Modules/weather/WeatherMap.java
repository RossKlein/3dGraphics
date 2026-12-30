package Ross.Modules.weather;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Where there is more and where less of each sort of cloud: noise over two axes of ground and one of time, so that the
 * weather of a place changes as time slides through it. It repeats along all three. The four channels are low clouds, how
 * tall they are, cirrus and ripples; every value is as common as any other, so that a share of 0.3 means a third of the sky.
 */
public final class WeatherMap {

    public static final int SIDE = 64, TIMES = 16, CHANNELS = 4;

    /** Hills of the coarsest noise along a side, and over all times. */
    private static final int ACROSS = 5, LATER = 3, OCTAVES = 3;

    private WeatherMap() { }

    /** A byte for each channel of each point, x first, then z, then time. */
    public static ByteBuffer make() {
        int        points = SIDE * SIDE * TIMES;
        ByteBuffer out    = ByteBuffer.allocateDirect(points * CHANNELS);
        float[]    noise  = new float[points];
        for (int channel = 0; channel < CHANNELS; channel++) {
            for (int i = 0; i < points; i++) noise[i] = (float) noise(i % SIDE, i / SIDE % SIDE, i / (SIDE * SIDE), channel);
            float[] sorted = noise.clone();
            Arrays.sort(sorted);
            for (int i = 0; i < points; i++) {
                int rank = Math.abs(Arrays.binarySearch(sorted, noise[i]));
                out.put(i * CHANNELS + channel, (byte) Math.round(255.0 * Math.min(rank, points - 1) / (points - 1)));
            }
        }
        return out;
    }

    private static double noise(int x, int z, int t, int salt) {
        double sum = 0, share = 1;
        for (int octave = 0; octave < OCTAVES; octave++, share *= .5) {
            int across = ACROSS << octave, later = LATER << octave;
            sum += share * smooth((double) x * across / SIDE, (double) z * across / SIDE, (double) t * later / TIMES, across, later, 10 * salt + octave);
        }
        return sum;
    }

    /** Values at whole numbers, blended between; the first two axes repeat after {@code across}, the third after {@code later}. */
    private static double smooth(double x, double z, double t, int across, int later, int salt) {
        int    x0 = (int) x, z0 = (int) z, t0 = (int) t;
        double fx = ease(x - x0), fz = ease(z - z0), ft = ease(t - t0), sum = 0;
        for (int i = 0; i < 8; i++) {
            int dx = i & 1, dz = i >> 1 & 1, dt = i >> 2;
            sum += (dx == 0 ? 1 - fx : fx) * (dz == 0 ? 1 - fz : fz) * (dt == 0 ? 1 - ft : ft)
                    * value((x0 + dx) % across, (z0 + dz) % across, (t0 + dt) % later, salt);
        }
        return sum;
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }

    private static double value(int x, int z, int t, int salt) {
        int n = x * 0x5F356495 ^ z * 0x3C6EF372 ^ t * 0x27D4EB2F ^ salt * 0x165667B1;
        n = (n ^ n >>> 15) * 0x2C1B3C6D;
        n = (n ^ n >>> 12) * 0x297A2D39;
        return ((n ^ n >>> 15) >>> 8) * 0x1p-24;
    }
}
