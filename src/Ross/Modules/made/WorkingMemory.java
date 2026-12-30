package Ross.Modules.made;

import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

/**
 * Keeps things that take a lot of memory while they are made from being made all at once, as at a first start, for which
 * there might not be enough. Waiting costs little, as those that have room use all cores.
 */
public final class WorkingMemory {

    /** The share of all memory that may be in use for this, and that in megabytes. */
    private static final double SHARE = .6;
    private static final int    ALL   = (int) Math.max(1, SHARE * (Runtime.getRuntime().maxMemory() >> 20));

    /** One for each megabyte. In order of asking, or what needs much of it would wait for ever. */
    private static final Semaphore FREE = new Semaphore(ALL, true);

    private WorkingMemory() { }

    /**
     * Makes something once there is room for it. On a worker, and not from within another call of this.
     *
     * @param megabytes that it takes at most while it is made; more than there are counts as all of them
     */
    public static <T> T with(int megabytes, Supplier<T> make) {
        int taken = Math.min(megabytes, ALL);
        FREE.acquireUninterruptibly(taken);
        try {
            return make.get();
        } finally {
            FREE.release(taken);
        }
    }
}
