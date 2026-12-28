package Ross.Modules.tree;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Random;

/**
 * Triangles of wood or of leaves while they are put together, and then as they go to the GPU. A vertex is
 * {@link #STRIDE} bytes: position as three floats, the unit normal in a signed 10-10-10-2 word, two floats of texture
 * coordinates and three more floats, which are
 *
 * <ul>
 *   <li>for wood, whose coordinates are metres round and along it: the coordinate round it that the bark has when reached
 *       from the other side, how much that one counts, 0 to 0.5, and how open to the sky it is, 0 to 1</li>
 *   <li>for leaves, whose coordinates are 0 to 1 over the picture: the number of the picture, how open to the sky, and a
 *       tint, from -1 dark and cool to 1 light and warm, 2 for withered</li>
 * </ul>
 */
public final class TreeMesh {

    public static final int STRIDE = 36;

    private static final int FLOATS = 11;

    private float[] vertices = new float[FLOATS * 1024];
    private int[]   indices  = new int[4096];
    private int     vertexCount, indexCount;
    private boolean stiff;

    /** Metres from the trunk that one more would stand for in the number of a picture, see {@link #stiffen}. */
    static final double REACH = 64;

    /**
     * For a tree whose trunk leans. Otherwise what is far from the middle of a tree counts as a branch, and such a trunk snakes in the wind. Wood of this kind
     * only sways as the whole tree does; and leaves by how far they are from the trunk, which is added to the number of their picture: metres / {@link #REACH}, below 0.5.
     */
    void stiffen() { stiff = true; }

    /** @return its number */
    int vertex(V at, V normal, double u, double v, double a, double b, double c) {
        int i = vertexCount * FLOATS;
        if (i + FLOATS > vertices.length) vertices = Arrays.copyOf(vertices, 2 * vertices.length);
        double[] all = {at.x(), at.y(), at.z(), normal.x(), normal.y(), normal.z(), u, v, a, b, c};
        for (int k = 0; k < FLOATS; k++) vertices[i + k] = (float) all[k];
        return vertexCount++;
    }

    void triangle(int a, int b, int c) {
        if (indexCount + 3 > indices.length) indices = Arrays.copyOf(indices, 2 * indices.length);
        indices[indexCount++] = a;
        indices[indexCount++] = b;
        indices[indexCount++] = c;
    }

    /** Moves all of it, level. */
    void move(double x, double z) {
        for (int i = 0; i < vertexCount * FLOATS; i += FLOATS) {
            vertices[i]     += (float) x;
            vertices[i + 2] += (float) z;
        }
    }

    /** Two triangles between the vertices {@code a} and {@code a + 1} and those {@code next} further on. */
    void quad(int a, int next) {
        triangle(a, a + 1, a + next + 1);
        triangle(a, a + next + 1, a + next);
    }

    /**
     * Puts its pieces, such as single bunches, in an order of chance, so that the first of them are a thinner version of it all.
     *
     * @param shares of the triangles, each up to 1
     * @return for each share how many indices from the first one on make it, with no piece cut in two
     */
    public int[] strew(float[] shares) {
        // A piece has vertices of its own, all of them behind those of the one before.
        int[] starts = new int[indexCount / 3 + 1];
        int   pieces = 0, highest = -1;
        for (int i = 0; i < indexCount; i += 3) {
            int a = indices[i], b = indices[i + 1], c = indices[i + 2];
            if (Math.min(a, Math.min(b, c)) > highest) starts[pieces++] = i;
            highest = Math.max(highest, Math.max(a, Math.max(b, c)));
        }
        starts[pieces] = indexCount;
        int[] order = new int[pieces];
        for (int i = 0; i < pieces; i++) order[i] = i;
        Random random = new Random(1);
        for (int i = pieces - 1; i > 0; i--) {
            int other = random.nextInt(i + 1), kept = order[i];
            order[i]     = order[other];
            order[other] = kept;
        }
        int[] strewn = new int[indices.length], ends = new int[shares.length];
        int   count  = 0;
        for (int piece : order) {
            int length = starts[piece + 1] - starts[piece];
            System.arraycopy(indices, starts[piece], strewn, count, length);
            count += length;
            for (int k = 0; k < shares.length; k++) if (ends[k] == 0 && count >= shares[k] * indexCount) ends[k] = count;
        }
        indices = strewn;
        return ends;
    }

    /** Metres of a vertex along x, y or z, by the number of the axis. */
    float at(int vertex, int axis) { return vertices[vertex * FLOATS + axis]; }

    public int vertexCount() { return vertexCount; }

    public int triangles() { return indexCount / 3; }

    public ByteBuffer vertices() {
        ByteBuffer out = buffer(vertexCount * STRIDE);
        for (int i = 0; i < vertexCount * FLOATS; i += FLOATS) {
            for (int k = 0; k < 3; k++) out.putFloat(vertices[i + k]);
            out.putInt(snorm10(vertices[i + 3]) | snorm10(vertices[i + 4]) << 10 | snorm10(vertices[i + 5]) << 20 | (stiff ? 1 << 30 : 0));
            for (int k = 6; k < FLOATS; k++) out.putFloat(vertices[i + k]);
        }
        return out.flip();
    }

    /** Unsigned shorts. */
    public ByteBuffer indices() {
        ByteBuffer out = buffer(indexCount * Short.BYTES);
        for (int i = 0; i < indexCount; i++) out.putShort((short) indices[i]);
        return out.flip();
    }

    private static ByteBuffer buffer(int bytes) {
        return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
    }

    private static int snorm10(float value) {
        return Math.round(Math.max(-1f, Math.min(1f, value)) * 511f) & 0x3FF;
    }
}