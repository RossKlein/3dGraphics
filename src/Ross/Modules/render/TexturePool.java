package Ross.Modules.render;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL46.*;

/**
 * Textures of one size, format and number of mip levels as the layers of one array, so that a shader picks among them by
 * number and nothing is bound between two draws. To textures what {@link MeshPool} is to meshes: it grows as they are
 * added, and they cannot be removed one by one. RGBA8, repeating, with trilinear and anisotropic filtering.
 *
 * <p>GL thread only. Own it through a {@link GpuScope}.
 */
public final class TexturePool {

    private static final float ANISOTROPY = 16f;

    private final int size;
    private final int levels;

    private int texture;
    private int capacity;
    private int count;

    /**
     * @param size   texels a side of every texture, a power of two
     * @param layers that there is room for at first
     */
    public TexturePool(int size, int layers) {
        this.size     = size;
        this.levels   = Integer.numberOfTrailingZeros(size) + 1;
        this.capacity = Math.max(1, layers);
        this.texture  = create(capacity);
    }

    /**
     * Copies one texture into the pool.
     *
     * @param mips direct buffers of RGBA8, the finest first and each half as wide as the one before, down to one texel
     * @return the layer it is in
     */
    public int add(ByteBuffer[] mips) {
        if (mips.length != levels) {
            throw new IllegalArgumentException(mips.length + " mip levels for a pool of " + levels);
        }
        for (int level = 0; level < levels; level++) {
            int wide = size >> level;
            if (mips[level].remaining() != wide * wide * 4) {
                throw new IllegalArgumentException("Level " + level + " is not " + wide + " texels square");
            }
        }
        if (count == capacity) grow();
        for (int level = 0; level < levels; level++) {
            int wide = size >> level;
            glTextureSubImage3D(texture, level, 0, 0, count, wide, wide, 1, GL_RGBA, GL_UNSIGNED_BYTE, mips[level]);
        }
        return count++;
    }

    /** Binds the array to a texture unit. */
    public void bind(int unit) {
        glBindTextureUnit(unit, texture);
    }

    public void dispose() {
        glDeleteTextures(texture);
    }

    private int create(int layers) {
        int made = glCreateTextures(GL_TEXTURE_2D_ARRAY);
        glTextureStorage3D(made, levels, GL_RGBA8, size, size, layers);
        glTextureParameteri(made, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTextureParameteri(made, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameteri(made, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTextureParameteri(made, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTextureParameterf(made, GL_TEXTURE_MAX_ANISOTROPY,
                Math.min(ANISOTROPY, glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY)));
        return made;
    }

    /** A larger array with the old layers, copied on the GPU: storage cannot be resized. */
    private void grow() {
        int larger = create(capacity * 2);
        for (int level = 0; level < levels; level++) {
            int wide = size >> level;
            glCopyImageSubData(texture, GL_TEXTURE_2D_ARRAY, level, 0, 0, 0,
                    larger, GL_TEXTURE_2D_ARRAY, level, 0, 0, 0, wide, wide, count);
        }
        glDeleteTextures(texture);
        texture   = larger;
        capacity *= 2;
    }
}
