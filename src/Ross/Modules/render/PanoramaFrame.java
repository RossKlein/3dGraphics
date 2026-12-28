package Ross.Modules.render;

import Ross.Modules.view.FrameSnapshot;

/**
 * One side of the {@link Panorama} being drawn. The shaders see its view through {@code FrameData}, with positions still relative to the
 * camera; this is for a feature to decide what to draw.
 *
 * @param view  the frame's own, of the camera
 * @param sight what is seen on this side
 * @param x     of the place that it is seen from, from the camera, as are {@code y} and {@code z}
 */
public record PanoramaFrame(FrameSnapshot view, Sight sight, float x, float y, float z) { }
