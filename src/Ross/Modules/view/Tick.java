package Ross.Modules.view;

import Ross.Modules.input.InputState;

/**
 * What one update tick works from.
 *
 * @param seconds time since the previous tick, 0 while paused
 * @param input   mouse and wheel movement is removed while paused; keys are not
 * @param camera  already moved for this tick
 */
public record Tick(double seconds, InputState input, Camera camera) { }
