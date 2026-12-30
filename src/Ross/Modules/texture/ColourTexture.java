package Ross.Modules.texture;

/**
 * A finished texture with colours of its own that repeats, in two images as they go to the GPU.
 *
 * @param texels   across the finest level
 * @param metres   that the texture covers
 * @param maxSlope metres of height to a metre
 * @param lowest   metres
 * @param highest  metres
 * @param colour   levels of RGBA8: the unshaded colour and the height, {@code lowest} to {@code highest}; the finest
 *                 first, row 0 the bottom one
 * @param slope    levels of RG8: the slope of the height to the right and upward, each -{@code maxSlope} to
 *                 +{@code maxSlope}
 */
public record ColourTexture(int texels, float metres, float maxSlope, float lowest, float highest, byte[][] colour,
                            byte[][] slope) { }
