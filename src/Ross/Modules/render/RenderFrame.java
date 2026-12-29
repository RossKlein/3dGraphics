package Ross.Modules.render;

import Ross.Modules.view.FrameSnapshot;

import java.util.function.IntSupplier;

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
 * @param depthNow     copies the depth of what is drawn by now into a texture and gives that, for {@link RenderStage#OPAQUE}
 *                     features; it is always the same one
 * @param litNow       makes a smaller copy of the picture as it is by now and gives that texture, for {@link RenderStage#TRANSPARENT}
 *                     features that mirror it; its levels are ever smaller and softer, and it is always the same one
 * @param shafts       whether the air is lit in shafts of light
 * @param kinds        the last of the textures that {@link RenderStage#OPAQUE} features draw to, see {@code common/surface.glsl}
 */
public record RenderFrame(FrameSnapshot view, Sight sight, int width, int height, double seconds, int depthTexture, IntSupplier depthNow,
                          IntSupplier litNow, boolean shafts, IntSupplier kinds) { }
