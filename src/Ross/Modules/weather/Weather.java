package Ross.Modules.weather;

/**
 * What the sky and the wind do. Every number of the {@link Air} is a line of noise that time slides along, each at a pace of
 * its own, so that all mixtures come up. The player can hold on to one {@link Sky} instead; either way what was turns
 * slowly into what is.
 *
 * <p>One for each world, moved on by the update thread.
 */
public final class Weather {

    /** Seconds after which a line of noise has another value: cover, tall, wisps, waves, wind, and the way that it blows. */
    private static final double[] PACE = {260, 420, 340, 380, 170, 600};
    /** Seconds in which most of a change is over. */
    private static final double TURNS = 5;
    /** Metres a second that clouds are carried by a wind of 1. */
    private static final double SPEED = 16;
    /** Where it mostly blows to, as an angle from x to z: what is bent by it for good is bent that way. And how far it strays. */
    private static final double MOSTLY = Math.atan2(.51, .86), STRAYS = .6;

    /** For all worlds, chosen by the player. */
    private static volatile Sky chosen = Sky.BY_ITSELF;

    private final long    seed;
    private final float[] now = new float[Sky.CLEAR.air.length];
    private double seconds, driftX, driftZ;

    public Weather(long seed) {
        this.seed = seed;
        System.arraycopy(wanted(), 0, now, 0, now.length);
    }

    public static Sky chosen() { return chosen; }

    /** Goes on to the next one; after the last comes the first. */
    public static void next() { chosen = Sky.values()[(chosen.ordinal() + 1) % Sky.values().length]; }

    public void advance(double step) {
        seconds += step;
        float[] wanted = wanted();
        double  share  = 1 - Math.exp(-step / TURNS);
        for (int i = 0; i < now.length; i++) now[i] += (float) (share * (wanted[i] - now[i]));
        double way = way();
        driftX += Math.cos(way) * now[4] * SPEED * step;
        driftZ += Math.sin(way) * now[4] * SPEED * step;
    }

    public Air air() {
        double way = way();
        return new Air((float) seconds, (float) Math.cos(way), (float) Math.sin(way), now[4], (float) driftX, (float) driftZ, now[0], now[1], now[2], now[3]);
    }

    private double way() { return MOSTLY + STRAYS * (2 * line(5) - 1); }

    private float[] wanted() {
        Sky sky = chosen;
        if (sky != Sky.BY_ITSELF) return sky.air;
        // Mostly some fluffy clouds with the sun between them, seldom a grey sky; high clouds now and then, over few lands.
        double cover = line(0), tall = line(1), wisps = line(2), waves = line(3);
        return new float[] {(float) (.12 + .20 * cover + .65 * ramp(.86, .97, cover)), (float) ramp(.50, .85, tall), (float) (.45 * ramp(.50, .85, wisps)),
                (float) (.35 * ramp(.70, .90, waves)), (float) (.25 + .55 * line(4) + .35 * ramp(.5, .9, tall))};
    }

    /** 0 to 1. */
    private double line(int which) {
        double at = seconds / PACE[which], floor = Math.floor(at), part = at - floor;
        part *= part * (3 - 2 * part);
        long cell = (long) floor;
        return (1 - part) * value(which, cell) + part * value(which, cell + 1);
    }

    private double value(int which, long cell) {
        long n = (seed ^ (which + 1) * 0x9E3779B97F4A7C15L ^ (cell + 1) * 0xC2B2AE3D27D4EB4FL) * 0xBF58476D1CE4E5B9L;
        n = (n ^ n >>> 31) * 0x94D049BB133111EBL;
        return ((n ^ n >>> 29) >>> 11) * 0x1p-53;
    }

    private static double ramp(double from, double to, double x) {
        double t = Math.max(0, Math.min(1, (x - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }
}
