package Ross.Modules.profile;

import java.util.function.LongSupplier;

/**
 * Where the program says what it is doing, and where the results are found.
 *
 * <pre>{@code
 * try (Profiler.Scope s = Profiler.scope("prepare")) {
 *     ...
 * }
 * }</pre>
 *
 * <p>A recorded thread only notes when scopes open and close. A thread of the profiler's own adds that up, twice a
 * second, into the {@link Profile} that {@link #latest} returns. Nothing here knows who looks at it.
 *
 * <p>Scopes on a thread that never called {@link #join} are ignored.
 */
public final class Profiler {

    /** Closes the scope it came from. Not to be kept. */
    public interface Scope extends AutoCloseable {
        @Override void close();
    }

    private static final Scope END = Profiler::end;

    private static final ThreadLocal<Recording> RECORDING = new ThreadLocal<>();

    private static final ProfileThread THREAD = new ProfileThread();

    static {
        THREAD.start();
    }

    private static volatile boolean detailed;

    private Profiler() { }

    // ---- Recording ---------------------------------------------------------

    /** From now on the calling thread is recorded, as part of {@code lane}. */
    public static void join(Lane lane) {
        RECORDING.set(record(lane));
    }

    /** The calling thread is about to end. */
    public static void leave() {
        Recording recording = RECORDING.get();
        if (recording != null) THREAD.remove(recording);
        RECORDING.remove();
    }

    /** A recording that is filled by hand, for something that is not a thread. One thread at a time may write to it. */
    public static Recording record(Lane lane) {
        Recording recording = new Recording(lane);
        THREAD.add(recording);
        return recording;
    }

    /** @param name always the same for the same work, and so without numbers that change */
    public static Scope scope(String name) {
        return open(name, Kind.WORK, 0);
    }

    /** A scope in which the thread only waits. */
    public static Scope waiting(String name) {
        return open(name, Kind.WAIT, 0);
    }

    /** @param waited nanoseconds between the job being ready to run and running */
    public static Scope job(String name, long waited) {
        return open(name, Kind.JOB, waited);
    }

    private static Scope open(String name, Kind kind, long waited) {
        Recording recording = RECORDING.get();
        if (recording != null) recording.begin(name, kind, System.nanoTime(), waited);
        return END;
    }

    /** Closes the scope opened last, for whoever cannot use the {@link Scope}. */
    public static void end() {
        Recording recording = RECORDING.get();
        if (recording != null) recording.end(System.nanoTime());
    }

    /** A number to look at now and then, such as the length of a queue. Replaces the one of the same name. */
    public static void gauge(String name, LongSupplier value) {
        THREAD.gauge(name, value);
    }

    /** @param millis between two pictures of the screen if frames wait for it, or 0 */
    public static void setScreen(double millis) {
        THREAD.screen = millis;
    }

    // ---- Results -----------------------------------------------------------

    /** What has been added up since {@link #restart}, up to half a second old. From any thread; never null. */
    public static Profile latest() {
        return THREAD.latest();
    }

    /** Forgets everything and begins anew. From any thread. */
    public static void restart() {
        THREAD.restart();
    }

    /** Whether somebody is looking, so that what is not free to measure is measured too: the graphics card. */
    public static void setDetailed(boolean on) {
        detailed = on;
    }

    public static boolean detailed() {
        return detailed;
    }
}