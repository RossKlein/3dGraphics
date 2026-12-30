package Ross.Modules.view;

import Ross.Modules.input.InputState;
import org.lwjgl.glfw.GLFW;

/**
 * The time in a scene that plays by itself, from 0 to its length, where it stays. Space holds it and lets it go on, the arrow keys
 * wind it back and forth while they are held, and R begins anew.
 *
 * <p>The update thread calls {@link #advance} and the render thread {@link #show}; the rest may be used from any thread.
 */
public final class Sequence {

    /** How many times faster it goes while it is wound. */
    private static final double WINDS = 4;

    /** Seconds that it goes on at most without a tick, so that it stands still while the world is paused. */
    private static final double MOST = 0.1;

    /**
     * While it has to wait for something it does not get to its end: it comes to rest this many seconds before that, over about as many as the
     * second number has.
     */
    private static final double STOPS = 0.3, SLOWS = 0.5;
    /** How much of its pace it gets back in each second once it need not wait any more. */
    private static final double RISES = 2;

    /** Where it was at a tick, when that was, and how fast it goes since. */
    private record Moment(double seconds, long at, double pace) { }

    private final double begins, length, beyond, quietFrom, quietUntil;

    private volatile Moment  moment;
    private volatile double  shown;
    private volatile boolean playing = true;

    // Owned by the update thread.
    private boolean spaceWasDown;
    private boolean waits;

    /** Share of its pace that it has, which is less than all of it only because it waits or has just waited. */
    private volatile double eased = 1;

    /** @param length in seconds */
    public Sequence(double length) { this(0, length, 0, 0, 0); }

    /**
     * One that another world follows. It goes on a little beyond its end, as that world takes a tick or two to be there and nothing is to be
     * seen to stop until then.
     *
     * @param begins     the second that it begins at, now and with R
     * @param quietFrom  the second from which on next to nothing moves in the picture, so that a few late frames are not seen
     * @param quietUntil and until when
     */
    public Sequence(double begins, double length, double quietFrom, double quietUntil) {
        this(begins, length, MOST, quietFrom, quietUntil);
    }

    private Sequence(double begins, double length, double beyond, double quietFrom, double quietUntil) {
        this.beyond     = beyond;
        this.begins     = begins;
        this.shown      = begins;
        this.length     = length;
        this.quietFrom  = quietFrom;
        this.quietUntil = quietUntil;
    }

    /** Whether it is not to get to its end yet, from the next tick on. Update thread. */
    public void setWaits(boolean waits) { this.waits = waits; }

    /** Whether it stands, or nearly so, as it has to wait. */
    public boolean isWaiting() { return waits && eased < .5; }

    /** Whether nobody would see a few late frames now: in the quiet part, or while it waits. */
    public boolean isQuiet() {
        Moment last = moment;
        return last != null && (last.seconds >= quietFrom && last.seconds < quietUntil || waits && eased < .1);
    }

    /** @param now {@link System#nanoTime} */
    void advance(InputState input, long now) {
        boolean space = input.isKeyDown(GLFW.GLFW_KEY_SPACE);
        // Not if it was held before this began.
        if (space && !spaceWasDown && moment != null) playing = !playing;
        spaceWasDown = space;

        boolean back = input.isKeyDown(GLFW.GLFW_KEY_LEFT), on = input.isKeyDown(GLFW.GLFW_KEY_RIGHT);
        double  pace = back == on ? playing ? 1 : 0 : on ? WINDS : -WINDS;
        // By the clock and not by the length of the tick, so that frames between ticks go on from the same time.
        double  seconds = moment == null || input.isKeyDown(GLFW.GLFW_KEY_R) ? begins : at(now);

        double free  = waits ? Math.max(0, Math.min(1, (length - STOPS - seconds) / SLOWS)) : 1;
        double since = moment == null ? 0 : Math.max(0, Math.min(MOST, (now - moment.at) * 1e-9));
        eased  = Math.min(free, eased + since * RISES);
        moment = new Moment(seconds, now, pace > 0 ? pace * eased : pace);
    }

    /** The time that it has at a moment. */
    double at(long now) {
        Moment last = moment;
        if (last == null) return begins;
        double since = Math.max(0, Math.min(MOST, (now - last.at) * 1e-9));
        return Math.max(0, Math.min(length + beyond, last.seconds + last.pace * since));
    }

    /** The time that the frame of this moment shows, which {@link #shown} gives from then on. */
    double show(long now) { return shown = at(now); }

    /** The time that the newest frame shows, so that all that is in it goes by the same. */
    public double shown() { return shown; }

    public double length() { return length; }

    /** Seconds until its end. */
    public double left() { return Math.max(0, length - shown); }

    public boolean isPlaying() { return playing; }

    public boolean isAtEnd() {
        Moment last = moment;
        return last != null && last.seconds >= length;
    }

    /** Whether it is at its end and not held there. */
    public boolean hasEnded() { return playing && isAtEnd(); }
}
