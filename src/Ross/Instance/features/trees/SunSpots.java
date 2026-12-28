package Ross.Instance.features.trees;

import Ross.Modules.shaders.TreeShader;
import Ross.Modules.texture.Noise;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL45.*;

/**
 * How much sun gets through a crown, as a picture that repeats: spots of light with specks in them, for the shadows of leaves in
 * {@code tree/leaf.glsl}. Leaves lie over each other a dozen times in the shadow map, so working this out for each took a millisecond
 * a layer.
 */
final class SunSpots {

    /** That the picture covers is {@link TreeShader#SPOTS_METRES}; all sizes below have to go into that a whole number of times. */
    private static final int   TEXELS = 1024;
    /** Metres across the spots, the smaller ones that fray them, and what breaks them up. */
    private static final float SPOT = .5f, SMALLER = SPOT / 2.3f, SPECK = .24f;
    /** Of the noise, from where on light gets through and where all of it does. */
    private static final float OPENS = .54f, OPEN = .76f;

    private SunSpots() { }

    /** 0 to 1 for each texel, as a byte. Free it with {@link MemoryUtil#memFree}. */
    static ByteBuffer paint() {
        float[] spots = values(SPOT, 1), smaller = values(SMALLER, 2), specks = values(SPECK, 3);
        ByteBuffer texels = MemoryUtil.memAlloc(TEXELS * TEXELS);
        for (int i = 0; i < TEXELS * TEXELS; i++) {
            float share = Noise.smooth(OPENS, OPEN, .65f * spots[i] + .35f * smaller[i]);
            // The shadow map shows but four steps of brightness, see weave in the shader. Specks hide them.
            share += .5f * (specks[i] - .5f) * Noise.smooth(0, .2f, share);
            texels.put(i, (byte) Math.round(255 * Math.max(0, Math.min(1, share))));
        }
        return texels;
    }

    /** A random number for each cell, 0 to 1, and smoothly from one to the next. */
    private static float[] values(float metres, int seed) {
        int     cells = Math.round(TreeShader.SPOTS_METRES / metres);
        float[] out   = new float[TEXELS * TEXELS];
        for (int y = 0; y < TEXELS; y++) {
            float v = (y + .5f) * cells / TEXELS;
            int   j = (int) v, below = (j + 1) % cells;
            float down = Noise.smooth(0, 1, v - j);
            for (int x = 0; x < TEXELS; x++) {
                float u = (x + .5f) * cells / TEXELS;
                int   i = (int) u, next = (i + 1) % cells;
                float along = Noise.smooth(0, 1, u - i);
                float upper = Noise.unit(i, j, seed)     + (Noise.unit(next, j, seed)     - Noise.unit(i, j, seed))     * along;
                float lower = Noise.unit(i, below, seed) + (Noise.unit(next, below, seed) - Noise.unit(i, below, seed)) * along;
                out[y * TEXELS + x] = upper + (lower - upper) * down;
            }
        }
        return out;
    }

    /** A texture of what {@link #paint} made, which is freed. GL thread. */
    static int upload(ByteBuffer texels) {
        int texture = glCreateTextures(GL_TEXTURE_2D);
        glTextureStorage2D(texture, 1, GL_R8, TEXELS, TEXELS);
        glTextureSubImage2D(texture, 0, 0, 0, TEXELS, TEXELS, GL_RED, GL_UNSIGNED_BYTE, texels);
        glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        MemoryUtil.memFree(texels);
        return texture;
    }
}