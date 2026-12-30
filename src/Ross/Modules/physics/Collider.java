package Ross.Modules.physics;

import com.github.stephengold.joltjni.HeightFieldShapeConstants;
import com.github.stephengold.joltjni.HeightFieldShapeSettings;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.ShapeRefC;
import com.github.stephengold.joltjni.ShapeResult;
import com.github.stephengold.joltjni.Vec3;

import java.util.function.Supplier;

/**
 * The shape of something that stands still, and where it is. May be made on any thread.
 *
 * @param x     of its origin in the world, metres, as are {@code y} and {@code z}
 * @param level 0 for the exact shape, more for simpler ones
 * @param lines to show it by: x, y and z of both ends of each, metres from the corner {@code lineX, 0, lineZ} of the world
 */
public record Collider(ShapeRefC shape, double x, double y, double z, Quat turn, int level, double lineX, double lineZ, Supplier<float[]> lines) {

    /** Jolt wants an even number of points, so one row more than there is ground for is left empty. */
    private static final int EVEN = 1;

    /**
     * Ground of one height at each point, its squares cut from the corner with more x to the one with more z, as the drawn ones are.
     *
     * @param heights row by row, {@code side * side} of them, x growing along a row; {@code side} is odd
     * @param spacing metres between points
     * @param x       of the first point in the world, as is {@code z}
     */
    public static Collider ground(float[] heights, int side, double spacing, double x, double z, int level) {
        int     points = side + EVEN;
        float[] turned = new float[points * points];
        // Jolt cuts along the other diagonal, so it gets the ground turned by a quarter and turns it back
        for (int row = 0; row < points; row++) {
            for (int column = 0; column < points; column++) {
                turned[row * points + column] = row < side && column < side ? heights[(side - 1 - column) * side + row]
                                                                            : HeightFieldShapeConstants.cNoCollisionValue;
            }
        }
        HeightFieldShapeSettings settings = new HeightFieldShapeSettings(turned, new Vec3(0, 0, 0),
                new Vec3((float) spacing, 1, (float) spacing), points);
        settings.setBlockSize(2);
        ShapeResult made = settings.create();
        if (made.hasError()) throw new IllegalStateException("No collider for the ground: " + made.getError());
        ShapeRefC shape = made.get();
        made.close();
        settings.close();
        float half = (float) Math.sqrt(0.5);
        return new Collider(shape, x, 0, z + (side - 1) * spacing, new Quat(0, half, 0, half), level, x, z, () -> lines(heights, side, (float) spacing));
    }

    private static float[] lines(float[] heights, int side, float spacing) {
        float[] out = new float[(2 * side * (side - 1) + (side - 1) * (side - 1)) * 6];
        int n = 0;
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                if (x + 1 < side) n = line(out, n, heights, side, spacing, x, z, x + 1, z);
                if (z + 1 < side) n = line(out, n, heights, side, spacing, x, z, x, z + 1);
                if (x + 1 < side && z + 1 < side) n = line(out, n, heights, side, spacing, x + 1, z, x, z + 1);
            }
        }
        return out;
    }

    private static int line(float[] out, int n, float[] heights, int side, float spacing, int x0, int z0, int x1, int z1) {
        out[n++] = x0 * spacing;
        out[n++] = heights[z0 * side + x0];
        out[n++] = z0 * spacing;
        out[n++] = x1 * spacing;
        out[n++] = heights[z1 * side + x1];
        out[n++] = z1 * spacing;
        return n;
    }
}
