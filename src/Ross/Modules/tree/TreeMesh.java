package Ross.Modules.tree;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
    /** Where the pieces begin that {@link #strew} has put in another order, and then the end; null before. */
    private int[]   pieces;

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

    /** Turns the front of all triangles there are so far to the other side. Nothing drawn needs it, as trees are drawn from both. */
    void turnOver() {
        for (int i = 0; i < indexCount; i += 3) {
            int kept = indices[i + 1];
            indices[i + 1] = indices[i + 2];
            indices[i + 2] = kept;
        }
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
        int   count  = 0, done = 0;
        this.pieces = new int[pieces + 1];
        for (int piece : order) {
            int length = starts[piece + 1] - starts[piece];
            System.arraycopy(indices, starts[piece], strewn, count, length);
            count += length;
            this.pieces[++done] = count;
            for (int k = 0; k < shares.length; k++) if (ends[k] == 0 && count >= shares[k] * indexCount) ends[k] = count;
        }
        indices = strewn;
        return ends;
    }

    /**
     * Some of the triangles, which are close together.
     *
     * @param first its first index
     * @param ends  for each share that {@link #strew} was asked for, how many indices from there on belong to it; just one if it was not
     * @param box   round it, metres: the lowest and then the highest x, y and z
     */
    public record Part(int first, int[] ends, float[] box) { }

    /** Triangles that stay together where nothing else says which do. */
    private static final int RUN = 16;

    /**
     * Puts the triangles in parts that are close together each, so that a part can be left out when it is hidden.
     *
     * @param most triangles in one
     * @param ends what {@link #strew} gave, or null. Of each part the pieces keep their order
     */
    public List<Part> part(int most, int[] ends) {
        int[] starts = pieces;
        if (starts == null) {
            int runs = (indexCount + 3 * RUN - 1) / (3 * RUN);
            starts = new int[runs + 1];
            for (int i = 0; i <= runs; i++) starts[i] = Math.min(indexCount, i * 3 * RUN);
        }
        int     count  = starts.length - 1;
        float[] middle = new float[3 * count];
        for (int i = 0; i < count; i++) {
            for (int k = starts[i]; k < starts[i + 1]; k++) for (int axis = 0; axis < 3; axis++) middle[3 * i + axis] += at(indices[k], axis);
            for (int axis = 0; axis < 3; axis++) middle[3 * i + axis] /= starts[i + 1] - starts[i];
        }
        int[] order = new int[count];
        for (int i = 0; i < count; i++) order[i] = i;
        List<Part> out    = new ArrayList<>();
        int[]      sorted = new int[indices.length];
        split(order, 0, count, 3 * most, starts, middle, ends, sorted, 0, out);
        indices = sorted;
        pieces  = null;
        return out;
    }

    /** Halves some of the pieces along their longest side until few enough are together. Returns where the next index goes. */
    private int split(int[] order, int from, int to, int most, int[] starts, float[] middle, int[] ends, int[] sorted, int at, List<Part> out) {
        int     all = 0;
        float[] low = {1e9f, 1e9f, 1e9f}, high = {-1e9f, -1e9f, -1e9f};
        for (int n = from; n < to; n++) {
            all += starts[order[n] + 1] - starts[order[n]];
            for (int axis = 0; axis < 3; axis++) {
                low[axis]  = Math.min(low[axis], middle[3 * order[n] + axis]);
                high[axis] = Math.max(high[axis], middle[3 * order[n] + axis]);
            }
        }
        if (all > most && to - from > 1) {
            int axis = 0;
            for (int k = 1; k < 3; k++) if (high[k] - low[k] > high[axis] - low[axis]) axis = k;
            long[] keys = new long[to - from];
            for (int n = from; n < to; n++) keys[n - from] = (long) ((middle[3 * order[n] + axis] - low[axis]) * 1024) << 32 | order[n];
            Arrays.sort(keys);
            for (int n = from; n < to; n++) order[n] = (int) keys[n - from];
            int half = from + to >>> 1;
            at = split(order, from, half, most, starts, middle, ends, sorted, at, out);
            return split(order, half, to, most, starts, middle, ends, sorted, at, out);
        }
        Arrays.sort(order, from, to);
        int     first = at;
        int[]   own   = new int[ends == null ? 1 : ends.length];
        float[] box   = {1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f};
        for (int n = from; n < to; n++) {
            int start = starts[order[n]], length = starts[order[n] + 1] - start;
            System.arraycopy(indices, start, sorted, at, length);
            for (int k = start; k < start + length; k++) {
                for (int axis = 0; axis < 3; axis++) {
                    float x = at(indices[k], axis);
                    box[axis]     = Math.min(box[axis], x);
                    box[axis + 3] = Math.max(box[axis + 3], x);
                }
            }
            at += length;
            for (int k = 0; k < own.length; k++) if (ends == null || start < ends[k]) own[k] = at - first;
        }
        if (at > first) out.add(new Part(first, own, box));
        return at;
    }

    /** Metres of a vertex along x, y or z, by the number of the axis. */
    float at(int vertex, int axis) { return vertices[vertex * FLOATS + axis]; }

    /** x, y and z of each vertex, metres. */
    public float[] positions() {
        float[] out = new float[3 * vertexCount];
        for (int i = 0; i < out.length; i++) out[i] = at(i / 3, i % 3);
        return out;
    }

    /** The three vertices of each triangle. */
    public int[] corners() { return Arrays.copyOf(indices, indexCount); }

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