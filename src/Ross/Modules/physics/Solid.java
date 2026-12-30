package Ross.Modules.physics;

import com.github.stephengold.joltjni.IndexedTriangleList;
import com.github.stephengold.joltjni.MeshShapeSettings;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.ScaledShape;
import com.github.stephengold.joltjni.ShapeRefC;
import com.github.stephengold.joltjni.ShapeResult;
import com.github.stephengold.joltjni.Vec3;
import com.github.stephengold.joltjni.VertexList;

/**
 * The surface of something of which there are many copies, such as a rock. It is made once, and then each copy takes next to no time or
 * memory however many triangles it has. Any thread may make copies; {@link #close} comes after all of them are gone.
 */
public final class Solid {

    private final float[]   positions;
    private final int[]     indices;
    private final ShapeRefC shape;

    /** Lowest x, y and z, then highest. */
    private final float[] box = {1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f};

    /**
     * @param positions x, y and z of each point, metres
     * @param indices   three to a triangle, anticlockwise seen from outside: from inside it can be left
     */
    public Solid(float[] positions, int[] indices) {
        this.positions = positions;
        this.indices   = indices;
        this.shape     = shape(positions, indices);
        for (int i = 0; i < positions.length; i++) {
            box[i % 3]     = Math.min(box[i % 3], positions[i]);
            box[i % 3 + 3] = Math.max(box[i % 3 + 3], positions[i]);
        }
    }

    /** Lowest x, y and z, then highest, metres. Not to be changed. */
    public float[] box() { return box; }

    /**
     * The triangles are handed over as numbers. Each {@code IndexedTriangle} would be an object that Jolt's cleaner keeps an eye on: after half a minute of
     * flight there were 650,000, and to go through them Java stopped everything for up to 0.4 seconds.
     */
    private static ShapeRefC shape(float[] positions, int[] indices) {
        VertexList vertices = new VertexList();
        vertices.resize(positions.length / 3);
        for (int i = 0; i < positions.length; i += 3) vertices.set(i / 3, positions[i], positions[i + 1], positions[i + 2]);
        IndexedTriangleList none     = new IndexedTriangleList();
        MeshShapeSettings   settings = new MeshShapeSettings(vertices, none);
        settings.reserveIndexedTriangles(indices.length / 3);
        for (int i = 0; i < indices.length; i += 3) settings.addIndexedTriangle(indices[i], indices[i + 1], indices[i + 2]);
        settings.sanitize();
        ShapeResult made = settings.create();
        if (made.hasError()) throw new IllegalStateException("No collider: " + made.getError());
        ShapeRefC shape = made.get();
        made.close();
        settings.close();
        none.close();
        return shape;
    }

    /**
     * A copy.
     *
     * @param x     of its origin in the world, metres, as are {@code y} and {@code z}
     * @param turn  x, y, z and w of the quaternion that turns it, after it was stretched
     * @param wide  times its size along its x and z, {@code tall} along its y
     * @param level see {@link Collider}
     */
    public Collider copy(double x, double y, double z, double[] turn, double wide, double tall, int level) {
        ShapeRefC scaled = new ScaledShape(shape.getPtr(), new Vec3((float) wide, (float) tall, (float) wide)).toRefC();
        Quat      quat   = new Quat((float) turn[0], (float) turn[1], (float) turn[2], (float) turn[3]).normalized();
        return new Collider(scaled, x, y, z, quat, level, x, z, () -> {
            float[]  moved = new float[positions.length];
            double[] at    = new double[3];
            for (int i = 0; i < moved.length; i += 3) {
                rotate(turn, positions[i] * wide, positions[i + 1] * tall, positions[i + 2] * wide, at);
                moved[i]     = (float) at[0];
                moved[i + 1] = (float) (at[1] + y);
                moved[i + 2] = (float) at[2];
            }
            return lines(moved, indices);
        });
    }

    /**
     * Something that there is only one of.
     *
     * @param positions of its points, metres from the place {@code x, y, z} in the world, unturned
     */
    public static Collider single(float[] positions, int[] indices, double x, double y, double z, int level) {
        return new Collider(shape(positions, indices), x, y, z, new Quat(), level, x, z, () -> {
            float[] moved = positions.clone();
            for (int i = 1; i < moved.length; i += 3) moved[i] += (float) y;
            return lines(moved, indices);
        });
    }

    /** Turns a point by a unit quaternion. */
    public static void rotate(double[] turn, double x, double y, double z, double[] to) {
        double tx = 2 * (turn[1] * z - turn[2] * y), ty = 2 * (turn[2] * x - turn[0] * z), tz = 2 * (turn[0] * y - turn[1] * x);
        to[0] = x + turn[3] * tx + turn[1] * tz - turn[2] * ty;
        to[1] = y + turn[3] * ty + turn[2] * tx - turn[0] * tz;
        to[2] = z + turn[3] * tz + turn[0] * ty - turn[1] * tx;
    }

    private static float[] lines(float[] at, int[] indices) {
        float[] out = new float[indices.length * 6];
        int n = 0;
        for (int t = 0; t < indices.length; t += 3) {
            for (int e = 0; e < 3; e++) {
                System.arraycopy(at, 3 * indices[t + e], out, n, 3);
                System.arraycopy(at, 3 * indices[t + (e + 1) % 3], out, n + 3, 3);
                n += 6;
            }
        }
        return out;
    }

    public void close() { shape.close(); }
}
