package Ross.Modules.render;

import Ross.Modules.profile.Lane;
import Ross.Modules.profile.Profiler;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A few threads that share the work of a frame with the drawing thread, for a millisecond or two at a time. The workers of
 * {@code JobScheduler} are no good for that: each may be busy with a piece of land for hundreds of milliseconds.
 */
final class FrameHelpers {

    /** One for every five threads of the processor, and no more than there are long lists in a frame. */
    private static final int COUNT = Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() / 5));

    /** Nanoseconds that the drawing thread keeps looking whether the others are done, before it sleeps until they are. */
    private static final long LOOKS = 200_000;

    /** Some tasks that are done at once. Made anew each time, so that a helper that comes late finds nothing left and does no harm. */
    private static final class Round {
        final Runnable[]    tasks;
        final Thread        asked = Thread.currentThread();
        final AtomicInteger next  = new AtomicInteger(), left;
        volatile Throwable  failure;

        Round(Runnable[] tasks) {
            this.tasks = tasks;
            this.left  = new AtomicInteger(tasks.length);
        }

        /** Does tasks until all are taken. */
        void work() {
            for (int i; (i = next.getAndIncrement()) < tasks.length; ) {
                try {
                    tasks[i].run();
                } catch (Throwable e) {
                    failure = e;
                } finally {
                    if (left.decrementAndGet() == 0) LockSupport.unpark(asked);
                }
            }
        }
    }

    private static final Round NOTHING = new Round(new Runnable[0]);

    private final Thread[] helpers;
    private volatile Round round = NOTHING;

    FrameHelpers() { this(COUNT); }

    FrameHelpers(int count) {
        helpers = new Thread[count];
        for (int i = 0; i < count; i++) {
            helpers[i] = new Thread(this::help, "frame-" + (i + 1));
            helpers[i].setDaemon(true);
            // the frame waits for them, and nothing waits for the workers
            helpers[i].setPriority(Thread.NORM_PRIORITY + 2);
            helpers[i].start();
        }
    }

    /**
     * Does some work for each of several things, together with the calling thread. Returns once all of it is done.
     *
     * @param own  what only the calling thread can do; it does that first, while the others begin
     * @param of   the things, those that take longest first
     * @param name of one, for profiles
     */
    <T> void run(Runnable own, List<T> of, Function<T, String> name, Consumer<T> work) {
        Runnable[] tasks = new Runnable[of.size()];
        for (int i = 0; i < tasks.length; i++) {
            T one = of.get(i);
            tasks[i] = () -> {
                try (Profiler.Scope s = Profiler.scope(name.apply(one))) {
                    work.accept(one);
                }
            };
        }
        Round now = new Round(tasks);
        round = now;
        for (int i = 0; i < Math.min(tasks.length, helpers.length); i++) LockSupport.unpark(helpers[i]);
        try {
            own.run();
        } finally {
            // Even if that failed: nobody may still be at work when the next frame begins.
            now.work();
            await(now);
            round = NOTHING;
        }
        if (now.failure != null) throw new IllegalStateException("Couldn't work out a frame", now.failure);
    }

    private static void await(Round now) {
        if (now.left.get() == 0) return;
        try (Profiler.Scope s = Profiler.waiting("wait for helpers")) {
            long since = System.nanoTime();
            while (now.left.get() > 0) {
                if (System.nanoTime() - since < LOOKS) Thread.onSpinWait();
                else                                   LockSupport.park(now);
            }
        }
    }

    private void help() {
        Profiler.join(Lane.WORKERS);
        Round last = NOTHING;
        while (true) {
            Round now = round;
            if (now == last) {
                LockSupport.park(this);
                continue;
            }
            last = now;
            now.work();
        }
    }
}
