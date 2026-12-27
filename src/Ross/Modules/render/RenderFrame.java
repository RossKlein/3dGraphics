package Ross.Modules.render;

import Ross.Modules.view.FrameSnapshot;

/**
 * What a {@link RenderFeature} needs to draw one frame.
 *
 * @param view         camera, sun and haze, the same for every feature; already uploaded as the {@code FrameData} block
 * @param sight        what the camera can see; for a feature that draws neither by {@link MeshPool#draw} nor as a
 *                     {@link ScatterRenderer}, which both ask it themselves
 * @param width        size of the bound render target in pixels
 * @param height       as {@code width}
 * @param seconds      since the previous frame
 * @param depthTexture depth of the solid world, for {@link RenderStage#TRANSPARENT} features; 0 in other stages
 */
public record RenderFrame(FrameSnapshot view, Sight sight, int width, int height, double seconds, int depthTexture) { }
