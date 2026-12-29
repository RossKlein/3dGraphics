package Ross.Modules.render;

import Ross.Modules.view.FrameSnapshot;

/**
 * One layer of the shadow map being drawn. The shaders see the sun's view through {@code FrameData}, with positions
 * still relative to the camera; this is for a feature to decide what to draw.
 *
 * @param layer  0 for the nearest, below {@link #LAYERS}
 * @param view   the frame's own, of the camera: levels of detail are chosen by it as when drawing to the screen
 * @param height of the screen's frame in pixels, for the same reason
 * @param sight  the layer's box as the sun sees it, endless towards it: what is behind the camera casts shadows too.
 *               It ends away from the sun, where the layer's depth does.
 *               Good for this frame only: it is reused
 * @param radius metres from the middle of the box to its sides
 * @param texel  metres across one texel of the layer
 * @param shade  what is in it casts nothing
 * @param marks  where shadows are needed, for {@link Hiding#needed}
 * @param rows   three times four numbers that take a camera-relative position to where it is in the layer, see {@code common/shadowbox.glsl}.
 *               Good for this frame only, too
 */
public record ShadowFrame(int layer, FrameSnapshot view, int height, Sight sight, float radius, float texel, SunShade shade, ShadowMarks marks,
                          float[] rows) {

    public static final int LAYERS = 3;
}
