package Ross.Modules.soil;

import Ross.Modules.texture.Texture;

/**
 * One {@link Sand} as it goes to the GPU.
 *
 * @param colour unshaded, with the height in the fourth channel
 * @param slope  the slope of the height to the right and upward in the first two, each -{@code maxSlope} to
 *               +{@code maxSlope} with 0 at 128
 */
public record SandTextures(Texture colour, Texture slope) { }