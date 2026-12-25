package Ross.Modules.profile;

/**
 * The scopes that one thread has opened and closed, on their way to the {@link ProfileThread}. A ring with one writer
 * and one reader, so that recording takes no lock and allocates nothing.
 *
 * <p>When the reader falls behind, whole scopes are left out rather than an opening or closing alone.
 */
public final class Recording {

    private static final int SIZE = 1 << 14;    // a power of two

    final Lane lane;

    private final String[] names  = new String[SIZE];    // null closes the scope opened last
    private final Kind[]   kinds  = new Kind[SIZE];
    private final long[]   times  = new long[SIZE];
    private final long[]   waited = new long[SIZE];

    /** How many entries there have ever been. Each is written by one side only, after the entries it speaks for. */
    private volatile long written, read;

    // Of the writer.
    private int open, leftOut;

    Recording(Lane lane) {
        this.lane = lane;
    }

    // ---- The recorded thread ----------------------------------------------

    /**
     * @param time   in the terms of {@link System#nanoTime}
     * @param waited nanoseconds that this could have begun earlier, or 0
     */
    public void begin(String name, Kind kind, long time, long waited) {
        // Room is kept for closing everything that is open.
        if (leftOut > 0 || SIZE - (written - read) < open + 2) {
            leftOut++;
            return;
        }
        open++;
        put(name, kind, time, waited);
    }

    /** Closes the scope that was opened last; without one, does nothing. */
    public void end(long time) {
        if (leftOut > 0) {
            leftOut--;
        } else if (open > 0) {
            open--;
            put(null, null, time, 0);
        }
    }

    private void put(String name, Kind kind, long time, long wait) {
        int at = (int) written & SIZE - 1;
        names[at]  = name;
        kinds[at]  = kind;
        times[at]  = time;
        waited[at] = wait;
        written++;
    }

    // ---- The profiler's thread --------------------------------------------

    interface Reader {
        void begin(String name, Kind kind, long time, long waited);
        void end(long time);
    }

    void drain(Reader reader) {
        long until = written;
        for (long i = read; i < until; i++) {
            int at = (int) i & SIZE - 1;
            if (names[at] == null) reader.end(times[at]);
            else                   reader.begin(names[at], kinds[at], times[at], waited[at]);
        }
        read = until;
    }
}