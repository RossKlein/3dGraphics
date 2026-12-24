package Ross.Modules.render;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.view.FrameSnapshot;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.util.List;

import static org.lwjgl.opengl.GL45.*;

/**
 * The sun's shadows: depth as the sun sees it, in three layers of ever wider boxes round the camera, and what
 * {@code res/shaders/common/shadow.glsl} needs to look things up in them.
 *
 * <p>The nearest layer is drawn anew every frame, the two others in turn; each is kept with the box it was drawn for,
 * so a layer that is a frame old still lies where its casters are. A box is moved in whole texels only, reckoned from
 * the world's origin, so that edges do not crawl as the camera flies.
 *
 * <p>Lives as long as the {@link Renderer}, like the frame's uniforms. GL thread only.
 */
final class ShadowMap {

    static final int LAYERS = 3;

    private static final int BLOCK_BINDING = 2;    // Shadows in shadow.glsl
    private static final int TEXTURE_UNIT  = 7;
    private static final int BLOCK_FLOATS  = LAYERS * 12 + 4;

    /** Of the distance that the widest layer reaches, what each reaches. */
    private static final float[] SHARE = { 1f / 25, 1f / 5, 1 };

    /** Metres beyond its box that a layer's depth takes in toward and away from the sun: hills around, peaks below. */
    private static final float DEPTH_MARGIN = 500f;

    /** Sines of the sun's height between which shadows fade out: they grow endlessly long as it sets. */
    private static final float SUN_LOW = 0.02f, SUN_HIGH = 0.07f;

    private final int resolution;
    private final float[] radius = new float[LAYERS];
    private final int texture;
    private final int[] framebuffers = new int[LAYERS];
    private final int block;

    // Each layer as it was last drawn: the axes of its view (right, up, to the sun) and the middle of its box along
    // them, in metres from the world's origin.
    private final double[][] axes   = new double[LAYERS][9];
    private final double[][] centre = new double[LAYERS][3];
    private final boolean[]  drawn  = new boolean[LAYERS];
    private int turn;

    private final Mat4f   view       = new Mat4f().empty();
    private final Mat4f   projection = new Mat4f().empty();
    private final float[] planes     = new float[16];

    /**
     * @param resolution texels a side of each layer
     * @param distance   metres from the camera to which the widest layer reaches
     */
    ShadowMap(int resolution, float distance) {
        this.resolution = resolution;
        for (int i = 0; i < LAYERS; i++) radius[i] = distance * SHARE[i];

        texture = glCreateTextures(GL_TEXTURE_2D_ARRAY);
        glTextureStorage3D(texture, 1, GL_DEPTH_COMPONENT32F, resolution, resolution, LAYERS);
        glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        // Linear filtering of comparisons: each tap is already a blend of four.
        glTextureParameteri(texture, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
        glTextureParameteri(texture, GL_TEXTURE_COMPARE_FUNC, GL_LEQUAL);

        for (int i = 0; i < LAYERS; i++) {
            framebuffers[i] = glCreateFramebuffers();
            glNamedFramebufferTextureLayer(framebuffers[i], GL_DEPTH_ATTACHMENT, texture, 0, i);
            glNamedFramebufferDrawBuffer(framebuffers[i], GL_NONE);
            glNamedFramebufferReadBuffer(framebuffers[i], GL_NONE);
        }
        block = glCreateBuffers();
        glNamedBufferStorage(block, (long) BLOCK_FLOATS * Float.BYTES, GL_DYNAMIC_STORAGE_BIT);
    }

    /**
     * Draws the layers that are due from whatever of {@code features} casts shadows, then makes them ready to be read.
     * Leaves the viewport and {@code FrameData} changed.
     *
     * @param frameHeight pixels of the screen's frame
     * @param enabled     if not, nothing is drawn and nothing is in shadow
     */
    void draw(FrameSnapshot frame, List<RenderFeature> features, FrameUniforms uniforms, int frameHeight,
              boolean enabled) {
        Vec3f sun = frame.sunDir();
        float strength = enabled ? Math.max(0, Math.min(1, (sun.y() - SUN_LOW) / (SUN_HIGH - SUN_LOW))) : 0;
        if (strength > 0) {
            int due = 1 + (turn++ & 1);
            for (int i = 0; i < LAYERS; i++) {
                if (i == 0 || i == due || !drawn[i]) drawLayer(i, frame, features, uniforms, frameHeight);
            }
        } else {
            for (int i = 0; i < LAYERS; i++) drawn[i] = false;
        }
        upload(frame.cameraPos(), strength);
        glBindTextureUnit(TEXTURE_UNIT, texture);
    }

    private void drawLayer(int layer, FrameSnapshot frame, List<RenderFeature> features, FrameUniforms uniforms,
                           int frameHeight) {
        Vec3f sun    = frame.sunDir();
        Vec3f camera = frame.cameraPos();
        float  r     = radius[layer];
        double texel = 2.0 * r / resolution;

        // Right is level and across the sun's direction, which never stands overhead; up is what is left.
        double sx = sun.x(), sy = sun.y(), sz = sun.z();
        double length = Math.sqrt(sx * sx + sz * sz);
        double rx = sz / length, rz = -sx / length;
        double[] a = axes[layer];
        a[0] = rx;                    a[1] = 0;                 a[2] = rz;
        a[3] = sy * rz;               a[4] = sz * rx - sx * rz; a[5] = -sy * rx;
        a[6] = sx;                    a[7] = sy;                a[8] = sz;

        double[] c = centre[layer];
        for (int k = 0; k < 3; k++) c[k] = Math.floor(along(a, k, camera) / texel) * texel;
        float ox = (float) (along(a, 0, camera) - c[0]);
        float oy = (float) (along(a, 1, camera) - c[1]);
        float oz = (float) (along(a, 2, camera) - c[2]);
        float deep = r + DEPTH_MARGIN;

        view.m00((float) a[0]); view.m01((float) a[1]); view.m02((float) a[2]);
        view.m10((float) a[3]); view.m11((float) a[4]); view.m12((float) a[5]);
        view.m20((float) a[6]); view.m21((float) a[7]); view.m22((float) a[8]);
        view.m33(1);
        projection.m00(1 / r);
        projection.m03(ox / r);
        projection.m11(1 / r);
        projection.m13(oy / r);
        // Nearer to the sun is nearer.
        projection.m22(-1 / deep);
        projection.m23(-oz / deep);
        projection.m33(1);
        uniforms.upload(frame, view, projection);

        plane(0, a, 0, 1, r + ox);
        plane(1, a, 0, -1, r - ox);
        plane(2, a, 1, 1, r + oy);
        plane(3, a, 1, -1, r - oy);

        glBindFramebuffer(GL_FRAMEBUFFER, framebuffers[layer]);
        glViewport(0, 0, resolution, resolution);
        glEnable(GL_DEPTH_TEST);
        glDepthMask(true);
        glDisable(GL_BLEND);
        glClear(GL_DEPTH_BUFFER_BIT);
        // What is beyond the box toward the sun still casts: it is flattened onto its face instead of cut off.
        glEnable(GL_DEPTH_CLAMP);
        glEnable(GL_POLYGON_OFFSET_FILL);
        glPolygonOffset(1.5f, 2f);
        ShadowFrame shadow = new ShadowFrame(frame, frameHeight, planes, r, (float) texel);
        for (int i = 0; i < features.size(); i++) features.get(i).renderShadow(shadow);
        glDisable(GL_POLYGON_OFFSET_FILL);
        glDisable(GL_DEPTH_CLAMP);
        drawn[layer] = true;
    }

    private static double along(double[] axes, int axis, Vec3f p) {
        return axes[3 * axis] * p.x() + axes[3 * axis + 1] * p.y() + axes[3 * axis + 2] * p.z();
    }

    private void plane(int index, double[] a, int axis, int sign, float d) {
        planes[4 * index]     = (float) (sign * a[3 * axis]);
        planes[4 * index + 1] = (float) (sign * a[3 * axis + 1]);
        planes[4 * index + 2] = (float) (sign * a[3 * axis + 2]);
        planes[4 * index + 3] = d;
    }

    /**
     * For each layer the three rows that take a camera-relative position to its texture coordinates and depth, then
     * the metres to a texel of each layer and how much the shadows count.
     */
    private void upload(Vec3f camera, float strength) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer data = stack.callocFloat(BLOCK_FLOATS);
            for (int i = 0; i < LAYERS; i++) {
                double[] a = axes[i];
                float deep = radius[i] + DEPTH_MARGIN;
                // Across and up to 0 to 1 over the box; depth falls toward the sun.
                for (int k = 0; k < 3; k++) {
                    float scale = k < 2 ? 0.5f / radius[i] : -0.5f / deep;
                    for (int j = 0; j < 3; j++) data.put((float) a[3 * k + j] * scale);
                    data.put((float) (along(a, k, camera) - centre[i][k]) * scale + 0.5f);
                }
            }
            for (int i = 0; i < LAYERS; i++) data.put(2 * radius[i] / resolution);
            data.put(strength);
            glNamedBufferSubData(block, 0, data.flip());
        }
        glBindBufferBase(GL_UNIFORM_BUFFER, BLOCK_BINDING, block);
    }
}
