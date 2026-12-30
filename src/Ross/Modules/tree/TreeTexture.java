package Ross.Modules.tree;

import Ross.Modules.texture.Texture;

/**
 * A {@link Bark} or a picture of leaves as it goes to the GPU, in two images of four channels.
 *
 * @param colour unshaded; the fourth channel is the height of a bark, and for leaves whether there is one
 * @param slope  the slope of the height to the right and upward in the first two, each -{@code maxSlope} to
 *               +{@code maxSlope} with 0 at 128
 */
public record TreeTexture(Texture colour, Texture slope) { }