package Ross.Modules.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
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

    /** Where one mesh is in the buffers. What an indirect draw command needs, too. {@code box} is round all of it. */
    public record Range(int baseVertex, int firstIndex, int indexCount, Box box) { }

    /** From the mesh's own origin, metres. */
    public record Box(float x0, float y0, float z0, float x1, float y1, float z1) { }

    /** Unsigned shorts tell no more vertices of one mesh apart. */
    private static final int MAX_MESH_VERTICES = 1 << 16;

    /** Small, because doubling soon reaches what a world needs. */
    private static final long INITIAL_VERTEX_BYTES = 1 << 20;
    private static final long INITIAL_INDEX_BYTES  = 1 << 18;

    /** The single binding point of the vertex array that every attribute reads from. */
    private static final int BINDING = 0;

    private final int stride;
    /** Bytes from the start of a vertex to its position. */
    private final int position;
    private final int vao;

    private int  vertexBuffer;
    private int  indexBuffer;
    private long vertexCapacity = INITIAL_VERTEX_BYTES;
    private long indexCapacity  = INITIAL_INDEX_BYTES;
    private long vertexBytes;
    private long indexBytes;

    /**
     * @param stride bytes per vertex
     * @param layout with the position at location 0, as three floats
     */
    public MeshPool(int stride, List<Attribute> layout) {
        this.stride   = stride;
        this.position = position(layout);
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

    private static int position(List<Attribute> layout) {
        for (Attribute a : layout) {
            if (a.location() == 0 && a.components() == 3 && a.type() == GL_FLOAT) return a.offset();
        }
        throw new IllegalArgumentException("No position of three floats at location 0");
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

        Box box = boxOf(vertices);
        reserveVertices(vertexBytes + newVertexBytes);
        reserveIndices(indexBytes + newIndexBytes);
        send(vertices, vertexBuffer, vertexBytes);
        send(indices, indexBuffer, indexBytes);

        Range range = new Range((int) (vertexBytes / stride), (int) (indexBytes / Short.BYTES),
                newIndexBytes / Short.BYTES, box);
        vertexBytes += newVertexBytes;
        indexBytes  += newIndexBytes;
        return range;
    }

    private Box boxOf(ByteBuffer vertices) {
        float x0 = Float.POSITIVE_INFINITY, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
        ByteBuffer from = vertices.duplicate().order(ByteOrder.nativeOrder());
        for (int at = from.position() + position; at < from.limit(); at += stride) {
            float x = from.getFloat(at), y = from.getFloat(at + 4), z = from.getFloat(at + 8);
            x0 = Math.min(x0, x);
            y0 = Math.min(y0, y);
            z0 = Math.min(z0, z);
            x1 = Math.max(x1, x);
            y1 = Math.max(y1, y);
            z1 = Math.max(z1, z);
        }
        return new Box(x0, y0, z0, x1, y1, z1);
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

    /**
     * Draws one mesh, unless none of it is in sight. The pool must be bound, and the shader has to put the mesh where
     * it is said to be here, not turned.
     *
     * @param x     camera-relative place of its origin, as are {@code y} and {@code z}
     * @param scale times its own size
     */
    public void draw(Range mesh, Sight sight, float x, float y, float z, float scale) {
        Box b = mesh.box();
        if (!sight.box(x + scale * b.x0, y + scale * b.y0, z + scale * b.z0,
                       x + scale * b.x1, y + scale * b.y1, z + scale * b.z1)) return;
        glDrawElementsBaseVertex(GL_TRIANGLES, mesh.indexCount(), GL_UNSIGNED_SHORT,
                (long) mesh.firstIndex() * Short.BYTES, mesh.baseVertex());
    }

    /**
     * Draws one mesh, whose record the shader looks up by its number and which is known to be in sight. The pool must be bound.
     *
     * @param number the shader finds it in {@code gl_BaseInstance}
     */
    public void draw(Range mesh, int number) {
        glDrawElementsInstancedBaseVertexBaseInstance(GL_TRIANGLES, mesh.indexCount(), GL_UNSIGNED_SHORT,
                (long) mesh.firstIndex() * Short.BYTES, 1, mesh.baseVertex(), number);
    }

    /**
     * Draws many meshes, each any number of times, in one call. What is in sight is for the caller to pick, as
     * {@link ScatterRenderer} does. The pool must be bound, and a buffer of draw commands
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
