package Ross.Modules;

import java.io.OutputStream;
import java.io.PrintStream;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Minimal test harness: named cases with a timeout, assertions and a summary. */
public final class Check {

    /** Longest any case, or any single wait inside it, may take. */
    static final long TIMEOUT_MS = 5_000;

    public interface Body { void run() throws Throwable; }

    private static int passed = 0;
    private static int failed = 0;

    /** Runs a case on its own daemon thread, so a hang fails instead of blocking. */
    public static void run(String name, Body body) {
        run(name, TIMEOUT_MS, body);
    }

    /** As above for a case that computes for longer than {@link #TIMEOUT_MS}. */
    public static void run(String name, long timeoutMs, Body body) {
        PrintStream err = System.err;
        Throwable[] thrown = new Throwable[1];
        Thread t = new Thread(() -> {
            try { body.run(); } catch (Throwable e) { thrown[0] = e; }
        }, name);
        t.setDaemon(true);
        t.start();
        try { t.join(timeoutMs); } catch (InterruptedException e) { throw new AssertionError(e); }
        Throwable failure = t.isAlive() ? new AssertionError("timed out") : thrown[0];
        System.setErr(err);     // a case that hung inside quietly() never restored it
        if (failure == null) passed++; else failed++;
        System.out.println((failure == null ? "PASS  " : "FAIL  ") + name);
        if (failure != null) failure.printStackTrace(System.out);
    }

    public static void finish() {
        System.out.println(passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    /** Runs {@code body} with stderr discarded, for cases that provoke job failures. */
    static void quietly(Body body) throws Throwable {
        PrintStream err = System.err;
        System.setErr(new PrintStream(OutputStream.nullOutputStream()));
        try { body.run(); } finally { System.setErr(err); }
    }

    static void that(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void equal(Object expected, Object actual, String message) {
        that(Objects.equals(expected, actual), message + ": expected " + expected + " but was " + actual);
    }

    static void await(CountDownLatch latch, String what) throws InterruptedException {
        that(latch.await(TIMEOUT_MS, TimeUnit.MILLISECONDS), "timed out waiting for " + what);
    }
}
