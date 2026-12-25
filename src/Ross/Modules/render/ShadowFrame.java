package Ross.Modules.render;

import Ross.Modules.view.FrameSnapshot;

/**
 * One layer of the shadow map being drawn. The shaders see the sun's view through {@code FrameData}, with positions
 * still relative to the camera; this is for a feature to decide what to draw.
 *
 * @param layer  0 for the nearest, below {@link #LAYERS}
 * @param view   the frame's own, of the camera: levels of detail are chosen by it as when drawing to the screen
 * @param height of the screen's frame in pixels, for the same reason
 * @param planes four inward planes round the layer's box as the sun sees it, camera-relative: unit normal, then d, so
 *               that a point is inside if {@code dot(normal, p) + d >= 0}. Good for this frame only: it is reused
 * @param radius metres from the middle of the box to its sides
 * @param texel  metres across one texel of the layer
 */
public record ShadowFrame(int layer, FrameSnapshot view, int height, float[] planes, float radius, float texel) {

    public static final int LAYERS = 3;
}
