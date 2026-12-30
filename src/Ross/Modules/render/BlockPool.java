package Ross.Modules.render;

import org.lwjgl.system.MemoryUtil;

import java.util.Arrays;

import static org.lwjgl.opengl.GL45.*;

/**
 * Blocks of one size in a buffer that shaders read as a storage block, for things that come and go one by one. It
 * grows when it is full. GL thread only. Own it through a {@link GpuScope}.
 */
public final class BlockPool {

    private final int blockBytes;

    private int   buffer;
    private int   capacity;
    private int[] free;         // the blocks not in use, the next to be given out last
    private int   freeCount;

    /**
     * @param words    of one block
     * @param capacity blocks to start with
     */
    public BlockPool(int words, int capacity) {
        this.blockBytes = words * Integer.BYTES;
        free = new int[0];
        grow(capacity);
    }

    /** Copies a block in, whose words start at {@code from}. Returns its number, which stays the same until freed. */
    public int add(int[] words, int from) {
        if (freeCount == 0) grow(2 * capacity);
        int block = free[--freeCount];
        long copy = MemoryUtil.nmemAllocChecked(blockBytes);
        try {
            for (int i = 0; i < blockBytes / Integer.BYTES; i++) {
                MemoryUtil.memPutInt(copy + (long) i * Integer.BYTES, words[from + i]);
            }
            nglNamedBufferSubData(buffer, (long) block * blockBytes, blockBytes, copy);
        } finally {
            MemoryUtil.nmemFree(copy);
        }
        return block;
    }

    /** Gives a block back. What was drawn with it before is not affected. */
    public void free(int block) { free[freeCount++] = block; }

    public void bind(int binding) { glBindBufferBase(GL_SHADER_STORAGE_BUFFER, binding, buffer); }

    private void grow(int to) {
        int next = glCreateBuffers();
        glNamedBufferStorage(next, (long) to * blockBytes, GL_DYNAMIC_STORAGE_BIT);
        if (buffer != 0) {
            glCopyNamedBufferSubData(buffer, next, 0, 0, (long) capacity * blockBytes);
            glDeleteBuffers(buffer);
        }
        free = Arrays.copyOf(free, to);
        for (int block = to - 1; block >= capacity; block--) free[freeCount++] = block;
        buffer   = next;
        capacity = to;
    }

    public void dispose() { glDeleteBuffers(buffer); }
}