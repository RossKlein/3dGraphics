package Ross.Modules.view;

import Ross.Modules.math.Vec3f;

import java.util.Arrays;

/**
 * Where the camera was at the last few ticks, and when. A frame shows it a little while ago, between two of them, so that it moves
 * evenly whatever the frame rate. That is never ahead of the newest tick, where there may be a wall. Never changes.
 */
public final class Trail {

    /** Nanoseconds that a frame is behind: a tick, and some for one that comes late. */
    static final long BEHIND = 12_000_000;

    /** Enough for a few ticks that follow at once upon a late one. */
    private static final int MOST = 6;

    /** From the oldest to the newest. */
    private final Vec3f[] places;
    private final long[]  times;

    private Trail(Vec3f[] places, long[] times) {
        this.places = places;
        this.times  = times;
    }

    static Trail from(Vec3f place, long time) { return new Trail(new Vec3f[] {place}, new long[] {time}); }

    /** With one tick more. */
    Trail on(Vec3f place, long time) {
        int     from  = places.length < MOST ? 0 : 1, last = places.length - from;
        Vec3f[] where = Arrays.copyOfRange(places, from, from + last + 1);
        long[]  when  = Arrays.copyOfRange(times, from, from + last + 1);
        where[last] = place;
        when[last]  = time;
        return new Trail(where, when);
    }

    /** @param now {@link System#nanoTime} */
    Vec3f at(long now) {
        long shown = now - BEHIND;
        int  next  = places.length - 1;
        // differences, as the clock may run over
        if (shown - times[next] >= 0) return places[next];
        while (next > 0 && shown - times[next - 1] < 0) next--;
        if (next == 0) return places[0];
        Vec3f  a = places[next - 1], b = places[next];
        double t = (shown - times[next - 1]) / (double) (times[next] - times[next - 1]);
        return new Vec3f((float) (a.x + (b.x - a.x) * t), (float) (a.y + (b.y - a.y) * t), (float) (a.z + (b.z - a.z) * t));
    }
}