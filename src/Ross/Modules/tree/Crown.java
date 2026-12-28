package Ross.Modules.tree;

import java.util.Arrays;

/**
 * Where a tree has most of its leaves, metres from its foot: an upright cylinder. Ferns among its roots and single twigs that
 * stick out are left out of it.
 *
 * @param out from its trunk
 */
public record Crown(float low, float high, float out) {

    /** Shares of the leaves that are below its lower end, below its upper end and within it. */
    private static final double LOW = .10, HIGH = .99, WITHIN = .97;

    public static Crown of(TreeParts tree) {
        int count = 0;
        for (TreeMesh mesh : tree.leaves()) count += mesh.vertexCount();
        if (count == 0) return new Crown(0, 0, 0);
        float[] up = new float[count], out = new float[count];
        int     n  = 0;
        for (TreeMesh mesh : tree.leaves()) {
            for (int i = 0; i < mesh.vertexCount(); i++, n++) {
                up[n]  = mesh.at(i, 1);
                out[n] = (float) Math.hypot(mesh.at(i, 0), mesh.at(i, 2));
            }
        }
        Arrays.sort(up);
        Arrays.sort(out);
        return new Crown(up[(int) (LOW * count)], up[(int) (HIGH * count)], out[(int) (WITHIN * count)]);
    }

    /**
     * Metres to it from a point.
     *
     * @param x    from the point to the tree's foot, as are {@code y} and {@code z}
     * @param tall times its height, and {@code wide} times its width
     */
    public float away(float x, float y, float z, float tall, float wide) {
        double level = Math.max(0, Math.hypot(x, z) - out * wide), steep = Math.max(0, Math.max(y + low * tall, -y - high * tall));
        return (float) Math.hypot(level, steep);
    }
}
