package Ross.Modules.view;

import Ross.Modules.input.InputState;
import Ross.Modules.math.Vec3f;

/**
 * What one update tick works from.
 *
 * @param seconds time since the previous tick, 0 while paused
 * @param input   mouse and wheel movement is removed while paused; keys are not
 * @param camera  already moved for this tick
 * @param centre  the place that the world is drawn around, as {@link FrameSnapshot#centre} has it
 */
public record Tick(double seconds, InputState input, Camera camera, Vec3f centre) { }
