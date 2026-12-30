package Ross.Modules.view;

/** Time in the world. Written by the UI on the render thread, read by the update thread. */
public final class WorldClock {

    private volatile float   timeOfDay;
    private volatile boolean paused;

    WorldClock(float timeOfDay) {
        this.timeOfDay = timeOfDay;
    }

    /** 0 = midnight, 0.25 = dawn, 0.5 = noon, 0.75 = dusk. */
    public float timeOfDay() { return timeOfDay; }

    public void setTimeOfDay(float timeOfDay) { this.timeOfDay = timeOfDay; }

    /** While paused the camera is frozen; the world is still drawn. */
    public boolean isPaused() { return paused; }

    public void setPaused(boolean paused) { this.paused = paused; }
}
