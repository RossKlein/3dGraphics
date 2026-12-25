package Ross.Modules.render;

import java.nio.ByteBuffer;
import java.util.List;

import static org.lwjgl.opengl.GL45.*;

/**
 * Many meshes of one vertex layout in one vertex and one index buffer, so that drawing another mesh does not need
 * another bind. For geometry that rarely changes. Grows as meshes are added; meshes cannot be removed one by one.
 *
 * <p>GL thread only. Own it through a {@link GpuScope}.
 */
public final class MeshPool {

    /**
     * One vertex attribute.
     *
     * @param location   in the vertex shader
     * @param components 1 to 4
     * @param type       GL type of each component, such as {@code GL_FLOAT}
     * @param normalised whether whole numbers arrive in the shader as 0 to 1, or -1 to 1 if signed
     * @param offset     bytes from the start of the vertex
     */
    public record Attribute(int location, int components, int type, boolean normalised, int offset) { }

    /** Where one mesh is in the buffers. What an indirect draw command needs, too. */
    public record Range(int baseVertex, int firstIndex, int indexCount) { }

    /** Unsigned shorts tell no more vertices of one mesh apart. */
    private static final int MAX_MESH_VERTICES = 1 << 16;

    /** Small, because doubling soon reaches what a world needs. */
    private static final long INITIAL_VERTEX_BYTES = 1 << 20;
    private static final long INITIAL_INDEX_BYTES  = 1 << 18;

    /** The single binding point of the vertex array that every attribute reads from. */
    private static final int BINDING = 0;

    private final int stride;
    private final int vao;

    private int  vertexBuffer;
    private int  indexBuffer;
    private long vertexCapacity = INITIAL_VERTEX_BYTES;
    private long indexCapacity  = INITIAL_INDEX_BYTES;
    private long vertexBytes;
    private long indexBytes;

    /** @param stride bytes per vertex */
    public MeshPool(int stride, List<Attribute> layout) {
        this.stride  = stride;
        vao          = glCreateVertexArrays();
        vertexBuffer = createBuffer(vertexCapacity);
        indexBuffer  = createBuffer(indexCapacity);
        glVertexArrayVertexBuffer(vao, BINDING, vertexBuffer, 0, stride);
        glVertexArrayElementBuffer(vao, indexBuffer);
        for (Attribute a : layout) {
            glEnableVertexArrayAttrib(vao, a.location());
            glVertexArrayAttribFormat(vao, a.location(), a.components(), a.type(), a.normalised(), a.offset());
            glVertexArrayAttribBinding(vao, a.location(), BINDING);
        }
    }

    // ---- Adding -----------------------------------------------------------

    /**
     * Copies one mesh into the pool.
     *
     * @param vertices whole vertices, laid out as the pool's layout says
     * @param indices  unsigned shorts counting from this mesh's own first vertex
     */
    public Range add(ByteBuffer vertices, ByteBuffer indices) {
        int newVertexBytes = vertices.remaining();
        int newIndexBytes  = indices.remaining();
        if (newVertexBytes % stride != 0) {
            throw new IllegalArgumentException(newVertexBytes + " bytes are not whole vertices of " + stride);
        }
        if (newVertexBytes / stride > MAX_MESH_VERTICES) {
            throw new IllegalArgumentException("A mesh of " + newVertexBytes / stride + " vertices is too large: "
                    + "16-bit indices reach " + MAX_MESH_VERTICES);
        }

        reserveVertices(vertexBytes + newVertexBytes);
        reserveIndices(indexBytes + newIndexBytes);
        send(vertices, vertexBuffer, vertexBytes);
        send(indices, indexBuffer, indexBytes);

        Range range = new Range((int) (vertexBytes / stride), (int) (indexBytes / Short.BYTES),
                newIndexBytes / Short.BYTES);
        vertexBytes += newVertexBytes;
        indexBytes  += newIndexBytes;
        return range;
    }

    private void reserveVertices(long bytes) {
        if (bytes <= vertexCapacity) return;
        vertexCapacity = doubled(vertexCapacity, bytes);
        vertexBuffer   = moved(vertexBuffer, vertexBytes, vertexCapacity);
        glVertexArrayVertexBuffer(vao, BINDING, vertexBuffer, 0, stride);
    }

    private void reserveIndices(long bytes) {
        if (bytes <= indexCapacity) return;
        indexCapacity = doubled(indexCapacity, bytes);
        indexBuffer   = moved(indexBuffer, indexBytes, indexCapacity);
        glVertexArrayElementBuffer(vao, indexBuffer);
    }

    private static long doubled(long capacity, long needed) {
        while (capacity < needed) capacity *= 2;
        return capacity;
    }

    /** Storage that only the GPU writes, so that the driver keeps it in video memory, where drawing is fastest. */
    private static int createBuffer(long capacity) {
        int buffer = glCreateBuffers();
        glNamedBufferStorage(buffer, capacity, 0);
        return buffer;
    }

    /** Copies data in by way of a buffer of its own, which the driver keeps until the GPU has read it. */
    private static void send(ByteBuffer data, int to, long offset) {
        int bytes = data.remaining();
        if (bytes == 0) return;
        int staging = glCreateBuffers();
        glNamedBufferStorage(staging, data, 0);
        glCopyNamedBufferSubData(staging, to, 0, offset, bytes);
        glDeleteBuffers(staging);
    }

    /** A larger buffer with the used part of {@code old}, which is deleted: storage cannot be resized. */
    private static int moved(int old, long used, long capacity) {
        int buffer = createBuffer(capacity);
        if (used > 0) glCopyNamedBufferSubData(old, buffer, 0, 0, used);
        glDeleteBuffers(old);
        return buffer;
    }

    // ---- Drawing ----------------------------------------------------------

    /** Binds the vertex array. Needed once before any number of {@link #draw} calls. */
    public void bind() {
        glBindVertexArray(vao);
    }

    /** Draws one mesh. The pool must be bound. */
    public void draw(Range mesh) {
        glDrawElementsBaseVertex(GL_TRIANGLES, mesh.indexCount(), GL_UNSIGNED_SHORT,
                (long) mesh.firstIndex() * Short.BYTES, mesh.baseVertex());
    }

    /**
     * Draws many meshes, each any number of times, in one call. The pool must be bound, and a buffer of draw commands
     * too, as {@link FrameList.Section#bind} does.
     *
     * @param offset   bytes from the start of that buffer to the first command
     * @param commands how many, one after another without gaps
     */
    public void drawIndirect(long offset, int commands) {
        glMultiDrawElementsIndirect(GL_TRIANGLES, GL_UNSIGNED_SHORT, offset, commands, 0);
    }

    public void dispose() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vertexBuffer);
        glDeleteBuffers(indexBuffer);
    }
}
