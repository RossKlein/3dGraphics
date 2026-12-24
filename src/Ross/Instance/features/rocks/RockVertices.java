package Ross.Instance.features.rocks;

import Ross.Modules.render.MeshPool;
import Ross.Modules.rock.RockMesh;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

import static org.lwjgl.opengl.GL33.*;

/**
 * Packs a {@link RockMesh} into what a {@link MeshPool} takes. Makes no GL calls, so it runs on a worker; the buffers
 * are the garbage collector's, so that a result nobody uploads is not leaked.
 *
 * <p>A vertex is 16 bytes: position as three floats, then one signed 10-10-10-2 word with the normal in octahedral
 * coordinates in x and y and how broken the surface is in z. {@code common/unpack.glsl} reads it.
 */
final class RockVertices {

    static final int STRIDE = 16;

    static final List<MeshPool.Attribute> LAYOUT = List.of(
            new MeshPool.Attribute(0, 3, GL_FLOAT, false, 0),
            new MeshPool.Attribute(1, 4, GL_INT_2_10_10_10_REV, true, 12));

    private RockVertices() { }

    static ByteBuffer vertices(RockMesh mesh) {
        ByteBuffer out = buffer(mesh.vertices() * STRIDE);
        float[] p = mesh.positions();
        float[] n = mesh.normals();
        for (int v = 0; v < mesh.vertices(); v++) {
            out.putFloat(p[3 * v]).putFloat(p[3 * v + 1]).putFloat(p[3 * v + 2]);
            out.putInt(pack(n[3 * v], n[3 * v + 1], n[3 * v + 2], mesh.broken()[v]));
        }
        return out.flip();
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
