package Ross.Instance.features.rocks;

import Ross.Modules.render.MeshPool;
import Ross.Modules.rock.RockMesh;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.lwjgl.opengl.GL33.*;

/**
 * Packs a {@link RockMesh} into what a {@link MeshPool} takes. Makes no GL calls, so it runs on a worker; the buffers
 * are the garbage collector's, so that a result nobody uploads is not leaked.
 *
 * <p>A vertex is 20 bytes: position as three floats, then one signed 10-10-10-2 word with the normal in octahedral
 * coordinates in x and y and how broken the surface is in z, then one more with the broad normal in x and y: the mean of
 * all faces that meet there, which unlike the normal is the same on both sides of a sharp edge.
 * {@code common/unpack.glsl} reads them.
 */
final class RockVertices {

    static final int STRIDE = 20;

    static final List<MeshPool.Attribute> LAYOUT = List.of(
            new MeshPool.Attribute(0, 3, GL_FLOAT, false, 0),
            new MeshPool.Attribute(1, 4, GL_INT_2_10_10_10_REV, true, 12),
            new MeshPool.Attribute(2, 4, GL_INT_2_10_10_10_REV, true, 16));

    private RockVertices() { }

    static ByteBuffer vertices(RockMesh mesh) {
        ByteBuffer out = buffer(mesh.vertices() * STRIDE);
        float[] p = mesh.positions();
        float[] n = mesh.normals();
        float[] broad = broad(mesh);
        for (int v = 0; v < mesh.vertices(); v++) {
            out.putFloat(p[3 * v]).putFloat(p[3 * v + 1]).putFloat(p[3 * v + 2]);
            out.putInt(pack(n[3 * v], n[3 * v + 1], n[3 * v + 2], mesh.broken()[v]));
            out.putInt(pack(broad[3 * v], broad[3 * v + 1], broad[3 * v + 2], 0));
        }
        return out.flip();
    }

    /** Per vertex the mean normal of the triangles at its position, whichever of the vertices there they use. */
    private static float[] broad(RockMesh mesh) {
        float[] p = mesh.positions();
        int[] indices = mesh.indices();
        Map<Place, double[]> sums = new HashMap<>();
        double[][] at = new double[mesh.vertices()][];
        for (int v = 0; v < at.length; v++) {
            at[v] = sums.computeIfAbsent(new Place(p[3 * v], p[3 * v + 1], p[3 * v + 2]), place -> new double[3]);
        }
        for (int t = 0; t < indices.length; t += 3) {
            int a = 3 * indices[t], b = 3 * indices[t + 1], c = 3 * indices[t + 2];
            double ux = p[b] - p[a], uy = p[b + 1] - p[a + 1], uz = p[b + 2] - p[a + 2];
            double vx = p[c] - p[a], vy = p[c + 1] - p[a + 1], vz = p[c + 2] - p[a + 2];
            double x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
            double length = Math.sqrt(x * x + y * y + z * z);
            if (length == 0) continue;
            for (int e = 0; e < 3; e++) {
                // by the angle there, so that it does not matter how a face was cut into triangles
                double weight = angle(p, 3 * indices[t + e], 3 * indices[t + (e + 1) % 3], 3 * indices[t + (e + 2) % 3])
                        / length;
                double[] sum = at[indices[t + e]];
                sum[0] += x * weight;
                sum[1] += y * weight;
                sum[2] += z * weight;
            }
        }
        float[] broad = new float[p.length];
        for (int v = 0; v < at.length; v++) {
            double length = Math.sqrt(at[v][0] * at[v][0] + at[v][1] * at[v][1] + at[v][2] * at[v][2]);
            for (int d = 0; d < 3; d++) {
                broad[3 * v + d] = length > 1e-6 ? (float) (at[v][d] / length) : mesh.normals()[3 * v + d];
            }
        }
        return broad;
    }

    private record Place(float x, float y, float z) { }

    /** Radians at {@code a} between the ways to the other two. */
    private static double angle(float[] p, int a, int b, int c) {
        double ux = p[b] - p[a], uy = p[b + 1] - p[a + 1], uz = p[b + 2] - p[a + 2];
        double vx = p[c] - p[a], vy = p[c + 1] - p[a + 1], vz = p[c + 2] - p[a + 2];
        double lengths = Math.sqrt((ux * ux + uy * uy + uz * uz) * (vx * vx + vy * vy + vz * vz));
        return lengths == 0 ? 0 : Math.acos(Math.max(-1, Math.min(1, (ux * vx + uy * vy + uz * vz) / lengths)));
    }

    /** Unsigned shorts; the pool rejects a mesh with too many vertices for them. */
    static ByteBuffer indices(RockMesh mesh) {
        ByteBuffer out = buffer(mesh.indices().length * Short.BYTES);
        for (int index : mesh.indices()) out.putShort((short) index);
        return out.flip();
    }

    private static ByteBuffer buffer(int bytes) {
        return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
    }

    /** x in the lowest ten bits, then y and z; the two bits of w stay 0. */
    private static int pack(float x, float y, float z, float broken) {
        // onto the octahedron, then its lower half folded out over the corners of the square
        float sum = Math.abs(x) + Math.abs(y) + Math.abs(z);
        float u = x / sum, w = y / sum;
        if (z < 0) {
            float folded = (1 - Math.abs(w)) * (u < 0 ? -1 : 1);
            w = (1 - Math.abs(u)) * (w < 0 ? -1 : 1);
            u = folded;
        }
        return snorm10(u) | snorm10(w) << 10 | snorm10(Math.max(0f, broken)) << 20;
    }

    private static int snorm10(float value) {
        return Math.round(Math.max(-1f, Math.min(1f, value)) * 511f) & 0x3FF;
    }
}
