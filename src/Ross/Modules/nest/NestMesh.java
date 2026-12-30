package Ross.Modules.nest;

import Ross.Modules.tree.V;

import java.util.Arrays;

/**
 * Triangles of a nest as {@code nest/vertex.glsl} takes them, metres from the place on the limb that it is on.
 *
 * @param colours four numbers a corner, the last of which is what it belongs to: {@link #EGG}, {@link #WALL} to {@link #FLOOR}, or {@link #TWIG}
 * @param places  two numbers a corner: where it is in its texture, in tiles
 */
public record NestMesh(float[] positions, int[] indices, float[] colours, float[] normals, float[] places) {

    /** What a corner belongs to. The bowl changes from the one to the other. */
    static final float EGG = 0, WALL = 1, FLOOR = 2, TWIG = 3;

    static final class Builder {
        private float[] positions = new float[3 << 12], colours = new float[4 << 12], normals = new float[3 << 12], places = new float[2 << 12];
        private int[]   indices = new int[6 << 12];
        private int corners, count;

        /** @param light that the colour is multiplied by */
        int corner(V at, V normal, int colour, double light, double kind, double u, double v) {
            if (3 * corners == positions.length) {
                positions = Arrays.copyOf(positions, 2 * positions.length);
                colours   = Arrays.copyOf(colours, 2 * colours.length);
                normals   = Arrays.copyOf(normals, 2 * normals.length);
                places    = Arrays.copyOf(places, 2 * places.length);
            }
            put(positions, at);
            put(normals, normal);
            for (int k = 0; k < 3; k++) colours[4 * corners + k] = (float) Math.max(0, Math.min(1, light * (colour >> 16 - 8 * k & 255) / 255));
            colours[4 * corners + 3] = (float) kind;
            places[2 * corners]      = (float) u;
            places[2 * corners + 1]  = (float) v;
            return corners++;
        }

        private void put(float[] to, V v) {
            to[3 * corners]     = (float) v.x();
            to[3 * corners + 1] = (float) v.y();
            to[3 * corners + 2] = (float) v.z();
        }

        /** Joins rings of corners that were added one ring after the other. */
        void join(int first, int rings, int round) {
            if (count + 6 * rings * round > indices.length) indices = Arrays.copyOf(indices, Math.max(2 * indices.length, count + 6 * rings * round));
            for (int ring = 0; ring < rings - 1; ring++) {
                for (int side = 0; side < round - 1; side++) {
                    int a = first + ring * round + side, b = a + round;
                    for (int corner : new int[] {a, b, a + 1, a + 1, b, b + 1}) indices[count++] = corner;
                }
            }
        }

        NestMesh build() {
            return new NestMesh(Arrays.copyOf(positions, 3 * corners), Arrays.copyOf(indices, count), Arrays.copyOf(colours, 4 * corners),
                    Arrays.copyOf(normals, 3 * corners), Arrays.copyOf(places, 2 * corners));
        }
    }
}
