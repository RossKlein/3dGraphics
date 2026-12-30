package Ross.Modules.scene;

import Ross.Modules.Job;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.view.WorldView;

import java.util.List;

/**
 * A sequence that a world can play whenever it is asked to. What is seen in it and is not loaded yet is added first, while the world goes on
 * as it was, or before it is shown at all. Update thread only.
 */
public interface Staged {

    /** Called every tick from when it is wanted. @return new jobs, all of them {@link Job#background} */
    List<Job> getReady();

    /** How much of what it takes is there, 0 to 1. */
    float ready();

    /** Whether it can never be played. */
    boolean failed();

    /**
     * What it shows at some moment, for a frame that is drawn without being shown, before it follows another sequence. Only once it is ready.
     *
     * @param share of the whole, 0 to 1
     */
    FrameSnapshot rehearse(WorldView view, double share, float aspect);

    /**
     * Plays it from its beginning, for the first time or again. Only once it is ready.
     *
     * @param moving whether it comes out of the picture of another sequence, in which the camera is on its way already
     */
    void begin(WorldView view, boolean moving);
}
