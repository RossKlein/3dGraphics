package Ross.Modules.render;

import Ross.Modules.math.Mat4f;
import Ross.Modules.view.FrameSnapshot;

/**
 * What a picture can show: the space between its four sides, for the screen or for one layer of the shadow map, which
 * also ends away from the sun. All places are camera-relative. The graphics card drops what is outside by itself, but only after working out every vertex.
 *
 * <p>{@link MeshPool#draw} and {@link ScatterRenderer} ask it, so a feature that draws with either need not.
 */
public final class Sight {

    /**
     * Five inward planes: unit normal, then d, so that a point is inside if {@code dot(normal, p) + d >= 0}. The fifth
     * is the far end; all zeros for none.
     */
    private final float[] planes;

    /** @param planes 20 numbers, not copied */
    Sight(float[] planes) { this.planes = planes; }

    /** Of the camera. */
    static Sight of(FrameSnapshot frame) { return of(frame.view(), frame.projection(), 0, 0, 0); }

    /**
     * The last row of projection times view, plus and minus each of the first two.
     *
     * @param v     which way it looks, without where from
     * @param fromX of the place that it is seen from, from the camera, as are {@code fromY} and {@code fromZ}
     */
    static Sight of(Mat4f v, Mat4f p, float fromX, float fromY, float fromZ) {
        float[] planes = new float[20];
        for (int plane = 0; plane < 4; plane++) {
            int   row  = plane / 2;
            float sign = plane % 2 == 0 ? 1 : -1;
            float a = (row == 0 ? p.m00() : p.m10()) * sign + p.m30();
            float b = (row == 0 ? p.m01() : p.m11()) * sign + p.m31();
            float c = (row == 0 ? p.m02() : p.m12()) * sign + p.m32();
            float x = a * v.m00() + b * v.m10() + c * v.m20();
            float y = a * v.m01() + b * v.m11() + c * v.m21();
            float z = a * v.m02() + b * v.m12() + c * v.m22();
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            planes[4 * plane]     = x / length;
            planes[4 * plane + 1] = y / length;
            planes[4 * plane + 2] = z / length;
            planes[4 * plane + 3] = -(x * fromX + y * fromY + z * fromZ) / length;
        }
        return new Sight(planes);
    }

    /** Whether any of a sphere can be seen. */
    public boolean sphere(float x, float y, float z, float radius) {
        float[] p = planes;
        return p[0]  * x + p[1]  * y + p[2]  * z + p[3]  >= -radius
            && p[4]  * x + p[5]  * y + p[6]  * z + p[7]  >= -radius
            && p[8]  * x + p[9]  * y + p[10] * z + p[11] >= -radius
            && p[12] * x + p[13] * y + p[14] * z + p[15] >= -radius
            && p[16] * x + p[17] * y + p[18] * z + p[19] >= -radius;
    }

    /** Whether any of a box can be seen: for each side, its corner furthest inwards is tried. */
    public boolean box(float x0, float y0, float z0, float x1, float y1, float z1) {
        float[] p = planes;
        for (int i = 0; i < 20; i += 4) {
            float a = p[i], b = p[i + 1], c = p[i + 2];
            if (a * (a > 0 ? x1 : x0) + b * (b > 0 ? y1 : y0) + c * (c > 0 ? z1 : z0) + p[i + 3] < 0) return false;
        }
        return true;
    }
}
