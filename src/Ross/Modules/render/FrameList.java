package Ross.Modules.render;

import Ross.Modules.profile.Profiler;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL45.*;

/**
 * Everything that is drawn by instances in one frame: the draw commands and instance records of every feature, for every
 * picture that the frame draws. Written anew each frame, before anything is drawn.
 *
 * <p>It is laid out in the order in which the graphics card reads it, so that the card goes through it once from front
 * to back: picture by picture, in each feature by feature, and of each feature the commands followed by the records,
 * which the feature puts in the order of its commands. So a picture has records of its own, even of what another
 * picture shows too: to share them, the card would have to jump about among them.
 *
 * <p>The memory is mapped for good and has three parts, one to a frame, so that the CPU never writes what the card still
 * reads. One fence a frame is enough, however many features and pictures there are. The card reads the mapped memory
 * itself: copying the list to memory of the card's own first made the rocks no faster.
 *
 * <p>GL thread only, but for what is written to a {@link Section}: each begins on a line of the processor's cache of its own, so
 * that threads that fill different ones do not get in each other's way. The {@link Renderer} opens and closes it.
 */
public final class FrameList {

    /** Bytes of one command of {@code glMultiDrawElementsIndirect}: five ints. */
    public static final int COMMAND_BYTES = 20;

    private static final int  PARTS       = 3;
    private static final long FIRST_BYTES = 1 << 23;    // of a part, about twice what the densest jungle needs; it grows when a frame needs more, which shows
    /** No implementation asks for more between the offsets of two bound ranges of a storage buffer. */
    private static final int  ALIGNMENT   = 256;
    private static final long WAIT_NANOS  = 1_000_000_000L;

    private Memory memory = new Memory(FIRST_BYTES);
    /** What this frame has filled before, and is still to be drawn from. */
    private final List<Memory> full = new ArrayList<>();

    // ---- The renderer ------------------------------------------------------

    /** Begins a frame, waiting until the card is done with the one that had the same memory. */
    void begin() {
        memory.next();
    }

    /** Call after the last draw of the frame. */
    void end() {
        // Deleting is safe while the card still reads: the driver keeps the storage until it is done.
        for (Memory each : full) each.dispose();
        full.clear();
        memory.fence();
    }

    // ---- The features ------------------------------------------------------

    /**
     * Makes room for what one feature draws in one picture, behind all that was added before. Fill it at once.
     *
     * @param recordBytes of one instance, as the shader's storage block lays it out
     */
    public Section add(int recordBytes, int records, int commands) {
        long commandBytes = aligned((long) commands * COMMAND_BYTES);
        long bytes        = commandBytes + aligned((long) records * recordBytes);
        if (memory.used + bytes > memory.partBytes) {
            full.add(memory);
            memory = new Memory(Math.max(memory.partBytes, bytes) * 2);
        }
        long at = memory.used;
        memory.used += bytes;
        return new Section(memory, at, commandBytes, bytes);
    }

    /** One feature's commands and records for one picture. Good until the end of the frame. */
    public static final class Section {
        private final Memory memory;
        private final long   start, commandBytes, bytes;

        private Section(Memory memory, long start, long commandBytes, long bytes) {
            this.memory       = memory;
            this.start        = start;
            this.commandBytes = commandBytes;
            this.bytes        = bytes;
        }

        /** Address to write the draw commands to. Their first instance counts from this section's first record. */
        public long commands() { return memory.address + memory.offset() + start; }

        /** Address to write the records to. */
        public long records() { return commands() + commandBytes; }

        /**
         * Binds the records as the storage block at {@code binding}, and the list as the source of indirect draws.
         *
         * @return the offset of the first command, for the draw call
         */
        public long bind(int binding) {
            glBindBufferRange(GL_SHADER_STORAGE_BUFFER, binding, memory.buffer, memory.offset() + start + commandBytes,
                    Math.max(ALIGNMENT, bytes - commandBytes));
            glBindBuffer(GL_DRAW_INDIRECT_BUFFER, memory.buffer);
            return memory.offset() + start;
        }

        /** Binds the commands as the storage block at {@code binding}, for a shader that makes others from them. */
        public void bindCommands(int binding) {
            glBindBufferRange(GL_SHADER_STORAGE_BUFFER, binding, memory.buffer, memory.offset() + start, Math.max(ALIGNMENT, commandBytes));
        }

        public void unbind(int binding) {
            glBindBufferBase(GL_SHADER_STORAGE_BUFFER, binding, 0);
            glBindBuffer(GL_DRAW_INDIRECT_BUFFER, 0);
        }
    }

    // ---- Storage -----------------------------------------------------------

    private static long aligned(long bytes) {
        return (bytes + ALIGNMENT - 1) / ALIGNMENT * ALIGNMENT;
    }

    private static final class Memory {
        final long   partBytes;
        final long   address;
        final int    buffer;
        final long[] fences = new long[PARTS];
        int  part;
        long used;

        Memory(long partBytes) {
            this.partBytes = aligned(partBytes);
            long bytes = PARTS * this.partBytes;
            int  flags = GL_MAP_WRITE_BIT | GL_MAP_PERSISTENT_BIT | GL_MAP_COHERENT_BIT;
            buffer = glCreateBuffers();
            glNamedBufferStorage(buffer, bytes, flags);
            ByteBuffer mapped = glMapNamedBufferRange(buffer, 0, bytes, flags);
            if (mapped == null) throw new IllegalStateException("Couldn't map " + bytes + " bytes");
            address = MemoryUtil.memAddress(mapped);
        }

        long offset() { return part * partBytes; }

        void next() {
            part = (part + 1) % PARTS;
            used = 0;
            if (fences[part] == 0) return;
            try (Profiler.Scope s = Profiler.waiting("wait for the card")) {
                // Flushes, because a fence that is still queued on this side would never be reached.
                while (glClientWaitSync(fences[part], GL_SYNC_FLUSH_COMMANDS_BIT, WAIT_NANOS) == GL_TIMEOUT_EXPIRED) {
                    Thread.onSpinWait();
                }
            }
            glDeleteSync(fences[part]);
            fences[part] = 0;
        }

        void fence() {
            fences[part] = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        }

        void dispose() {
            for (long fence : fences) if (fence != 0) glDeleteSync(fence);
            glUnmapNamedBuffer(buffer);
            glDeleteBuffers(buffer);
        }
    }
}
