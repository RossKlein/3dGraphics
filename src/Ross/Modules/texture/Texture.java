package Ross.Modules.texture;

/**
 * A finished texture that repeats, as it goes to the GPU. A texel is four bytes: the slope of the height to the right
 * and upward, each -{@code maxSlope} to +{@code maxSlope}; the tone of the material, .5 on average and free of shading;
 * and the height, {@code lowest} to {@code highest}.
 *
 * @param texels   across the finest level
 * @param metres   that the texture covers
 * @param maxSlope metres of height to a metre
 * @param lowest   metres
 * @param highest  metres
 * @param levels   RGBA8, the finest first and each half as wide as the one before, down to one texel; row 0 is the
 *                 bottom one
 */
public record Texture(int texels, float metres, float maxSlope, float lowest, float highest, byte[][] levels) { }
