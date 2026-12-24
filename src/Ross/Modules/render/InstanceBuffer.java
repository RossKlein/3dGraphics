package Ross.Modules.render;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL45.*;

/**
 * A buffer for instance records and draw commands that are written anew every frame. It stays mapped, and is three
 * parts used in turn, each behind a fence, so the CPU never writes what the GPU is still reading.
 *
 * <p>Each frame: {@link #begin}, write through {@link #records} and {@link #commands}, {@link #bind}, draw,
 * {@link #end}. Records are read by the shader from a storage block, commands by an indirect draw.
 *
 * <p>GL thread only. Own it through a {@link GpuScope}.
 */
public final class InstanceBuffer {

    /** Bytes of one command of {@code glMultiDrawElementsIndirect}: five ints. */
    public static final int COMMAND_BYTES = 20;

    private static final int PARTS = 3;
    /** No implementation asks for more between the offsets of two bound ranges of a storage buffer. */
    private static final int ALIGNMENT = 256;
    private static final long WAIT_NANOS = 1_000_000_000L;

    private final int    recordBytes;
    private final long[] fences = new long[PARTS];

    private int  buffer;
    private long address;
    private int  recordCapacity;
    private int  commandCapacity;
    private long commandStart;      // from the start of a part
    private long partBytes;
    private int  part;

    /**
     * @param recordBytes of one instance, as the shader's storage block lays it out
     * @param records     to start with; the buffer grows when a frame needs more, as it does for commands
     */
    public InstanceBuffer(int recordBytes, int records, int commands) {
        this.recordBytes = recordBytes;
        allocate(records, commands);
    }

    // ---- Per frame --------------------------------------------------------

    /** Moves on to the next part, waiting until the GPU is done with it, and makes room for this much. */
    public void begin(int records, int commands) {
        if (records > recordCapacity || commands > commandCapacity) {
            // Deleting is safe while the GPU still reads: the driver keeps the storage until it is done.
            dispose();
            allocate(Math.max(records, recordCapacity + recordCapacity / 2),
                     Math.max(commands, commandCapacity + commandCapacity / 2));
            return;
        }
        part = (part + 1) % PARTS;
        await(part);
    }

    /** Where to write this frame's records. */
    public long records() {
        return address + part * partBytes;
    }

    /** Where to write this frame's draw commands. */
    public long commands() {
        return records() + commandStart;
    }

    /**
     * Binds this part's records as the storage block at {@code binding}, and the buffer as the source of indirect
     * draws.
     *
     * @return the offset of the commands, for the draw call
     */
    public long bind(int binding) {
        glBindBufferRange(GL_SHADER_STORAGE_BUFFER, binding, buffer, part * partBytes, commandStart);
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, buffer);
        return part * partBytes + commandStart;
    }

    /** Call after the last draw that reads this frame's part. Undoes {@link #bind}. */
    public void end(int binding) {
        fences[part] = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, binding, 0);
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, 0);
    }

    // ---- Storage ----------------------------------------------------------

    private void allocate(int records, int commands) {
        recordCapacity  = Math.max(1, records);
        commandCapacity = Math.max(1, commands);
        commandStart    = aligned((long) recordCapacity * recordBytes);
        partBytes       = commandStart + aligned((long) commandCapacity * COMMAND_BYTES);
        part            = 0;

        int flags = GL_MAP_WRITE_BIT | GL_MAP_PERSISTENT_BIT | GL_MAP_COHERENT_BIT;
        buffer = glCreateBuffers();
        glNamedBufferStorage(buffer, PARTS * partBytes, flags);
        ByteBuffer mapped = glMapNamedBufferRange(buffer, 0, PARTS * partBytes, flags);
        if (mapped == null) throw new IllegalStateException("Couldn't map " + PARTS * partBytes + " bytes");
        address = MemoryUtil.memAddress(mapped);
    }

    private static long aligned(long bytes) {
        return (bytes + ALIGNMENT - 1) / ALIGNMENT * ALIGNMENT;
    }

    private void await(int which) {
        if (fences[which] == 0) return;
        // Flushes, because a fence that is still queued on this side would never be reached.
        while (glClientWaitSync(fences[which], GL_SYNC_FLUSH_COMMANDS_BIT, WAIT_NANOS) == GL_TIMEOUT_EXPIRED) {
            Thread.onSpinWait();
        }
        glDeleteSync(fences[which]);
        fences[which] = 0;
    }

    public void dispose() {
        for (int i = 0; i < PARTS; i++) {
            if (fences[i] != 0) glDeleteSync(fences[i]);
            fences[i] = 0;
        }
        glUnmapNamedBuffer(buffer);
        glDeleteBuffers(buffer);
    }
}
