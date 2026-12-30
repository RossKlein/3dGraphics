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
 * @param kept   whether later frames go by it too, so that it needs all that is in the box
 * @param shade  what is in it casts nothing
 * @param marks  where shadows are needed, for {@link Hiding#needed}
 * @param rows   three times four numbers that take a camera-relative position to where it is in the layer, see {@code common/shadowbox.glsl}.
 *               Good for this frame only, too
 */
public record ShadowFrame(int layer, FrameSnapshot view, int height, Sight sight, float radius, float texel, boolean kept, SunShade shade, ShadowMarks marks,
                          float[] rows) {

    /** The last is only there while the camera comes down on a place from afar, see {@link ShadowMap}. */
    public static final int LAYERS = 4;

    /** The first that is too coarse for spots of light between leaves. */
    private static final int COARSE = 2;

    public boolean coarse() { return layer >= COARSE; }

    /** Whether all that is in the box casts, or only what does so where the marks say that it is needed. Good once those are made. */
    boolean all() { return kept || marks.all(); }

    /** Metres that are left of the way down from afar between which the last layer fades out. Nothing so far to the side is in the picture by then. */
    private static final float UNTIL = 150, FROM = 600;

    /** How much the shadows of all trees there are count, 0 to 1, those that only the last layer has. */
    public static float ofAllTrees(FrameSnapshot view) { return (float) Math.max(0, Math.min(1, (view.left() - UNTIL) / (FROM - UNTIL))); }
}
