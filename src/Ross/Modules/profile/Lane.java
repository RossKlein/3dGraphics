package Ross.Modules.profile;

/** What the profiler keeps apart. The threads of one lane are added up. */
public enum Lane {

    /** The drawing thread; a run is one frame. */
    FRAME("frame"),
    /** The worker threads, which have no runs: their work is a share of the time that has passed. */
    WORKERS(null),
    /** The graphics card, as it worked off a frame. */
    GRAPHICS_CARD("graphics card"),
    /** The update thread; a run is the work of one tick, without the sleep until the next. */
    TICK("tick");

    /** Name of the scope that is one run, or null if the lane has none. */
    public final String run;

    Lane(String run) {
        this.run = run;
    }
}