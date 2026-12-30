package Ross.Modules.render;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.profile.Profiler;
import Ross.Modules.view.FrameSnapshot;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.util.List;

import static org.lwjgl.opengl.GL45.*;

/**
 * The sun's shadows: depth as the sun sees it, in layers of ever wider boxes round the camera, and what
 * {@code res/shaders/common/shadow.glsl} needs to look things up in them.
 *
 * <p>All layers but the last are drawn anew every frame, as what is drawn into them goes by what is in the picture, see {@link ShadowMarks}. A box is
 * moved by two whole texels at a time, reckoned from the world's origin, so that edges do not crawl as the camera flies, nor what casts in a
 * weave of two.
 *
 * <p>While the camera comes down on a place from afar, see {@link FrameSnapshot#centre}, the boxes are round that place instead. They
 * do not move then, so no edge of theirs runs over the land, and one more layer has the shadows of all trees there are. It takes long to draw,
 * so that is done at the beginning and then kept.
 *
 * <p>High above the ground the middle layer is wider: nothing is near enough to show how fine it is otherwise.
 *
 * <p>Lives as long as the {@link Renderer}, like the frame's uniforms. GL thread only.
 */
final class ShadowMap {

    private static final int LAYERS = ShadowFrame.LAYERS;

    static final String[] LAYER_NAMES = { "near shadows", "middle shadows", "far shadows", "farthest shadows" };

    private static final int BLOCK_BINDING = 2;    // Shadows in shadow.glsl
    private static final int TEXTURE_UNIT  = 7;
    private static final int DEPTHS_UNIT   = 6;    // the same texture, read without comparing
    private static final int BLOCK_FLOATS  = LAYERS * 12 + 8;

    /** Of the distance that shadows reach, what each layer reaches, but for the {@link #WHOLE} one. */
    private static final float[] SHARE = { 1f / 25, 1f / 5, 1 };

    /**
     * How many times as wide the middle layer is from high up, and the metres to the nearest ground from which on it is
     * and below which it no longer is. It changes at once, as edges would crawl if it grew, and so seldom.
     */
    private static final float WIDER = 2, WIDER_FROM = 420, WIDER_UNTIL = 350;
    private static final int   MIDDLE = 1;

    /** The layer that is only there while the camera comes down from afar, and the metres it reaches: as far as trees do. */
    private static final int   WHOLE = 3;
    private static final float WHOLE_REACHES = 4100;

    /** Frames after which it is drawn once more, as something may still have been on its way to the graphics card at first. */
    private static final int   WHOLE_AGAIN = 20;
    /** Cosine of the angle that the sun may turn by, about half a degree, before it is drawn anew. */
    private static final float WHOLE_TURNS = 0.99996f;

    /** Metres from the camera to the middle of the boxes from which on it comes down from afar. */
    private static final float AFAR = 1;

    /** Rows for a layer that is not there: every point is far beside it. */
    private static final float[] NOWHERE = { 0, 0, 0, 10, 0, 0, 0, 10, 0, 0, 0, 0 };

    /** Metres beyond its box that a layer's depth takes in toward and away from the sun: hills around, peaks below. */
    private static final float DEPTH_MARGIN = 500f;

    /**
     * Sines of the sun's height between which shadows fade out: they grow endlessly long as it sets. The sun itself has
     * to be gone by the upper one, SUN_GONE in {@code common/light.glsl}, or it shines through everything.
     */
    private static final float SUN_LOW = 0f, SUN_HIGH = 0.02f;

    private final int resolution;
    private final float   distance;
    private final float[] radius = new float[LAYERS];
    private final int texture;
    private final int[] framebuffers = new int[LAYERS];
    private final int block;
    private final int plainly;    // the sampler that reads the depths as they are

    // Each layer: the axes of its view (right, up, to the sun) and the middle of its box along
    // them, in metres from the world's origin.
    private final double[][] axes   = new double[LAYERS][9];
    private final double[][] centre = new double[LAYERS][3];
    private final float[][]  rows   = new float[LAYERS][12];
    private final ShadowMarks marks;

    // Of the frame at hand: the layers that are due, or null, and how each is seen.
    private final ShadowFrame[] due         = new ShadowFrame[LAYERS];
    private final Mat4f[]       views       = new Mat4f[LAYERS];
    private final Mat4f[]       projections = new Mat4f[LAYERS];
    private final float[][]     planes      = new float[LAYERS][20];
    private float strength, whole;

    // Of the layer that is kept: the sun and the place that it was drawn for, and the frames since then
    private Vec3f keptSun, keptPlace;
    private int   keptFor;

    /**
     * @param resolution texels a side of each layer
     * @param distance   metres from the camera to which the widest layer reaches
     */
    ShadowMap(int resolution, float distance) {
        this.resolution = resolution;
        this.distance   = distance;
        marks = new ShadowMarks(resolution);
        for (int i = 0; i < LAYERS; i++) radius[i] = i == WHOLE ? WHOLE_REACHES : distance * SHARE[i];

        texture = glCreateTextures(GL_TEXTURE_2D_ARRAY);
        glTextureStorage3D(texture, 1, GL_DEPTH_COMPONENT32F, resolution, resolution, LAYERS);
        glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        // Linear filtering of comparisons: each tap is already a blend of four.
        glTextureParameteri(texture, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
        glTextureParameteri(texture, GL_TEXTURE_COMPARE_FUNC, GL_LEQUAL);

        plainly = glCreateSamplers();
        glSamplerParameteri(plainly, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glSamplerParameteri(plainly, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glSamplerParameteri(plainly, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glSamplerParameteri(plainly, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glSamplerParameteri(plainly, GL_TEXTURE_COMPARE_MODE, GL_NONE);

        for (int i = 0; i < LAYERS; i++) {
            views[i]        = new Mat4f().empty();
            projections[i]  = new Mat4f().empty();
            framebuffers[i] = glCreateFramebuffers();
            glNamedFramebufferTextureLayer(framebuffers[i], GL_DEPTH_ATTACHMENT, texture, 0, i);
            glNamedFramebufferDrawBuffer(framebuffers[i], GL_NONE);
            glNamedFramebufferReadBuffer(framebuffers[i], GL_NONE);
        }
        block = glCreateBuffers();
        glNamedBufferStorage(block, (long) BLOCK_FLOATS * Float.BYTES, GL_DYNAMIC_STORAGE_BIT);
    }

    /**
     * Settles which layers are due in this frame and where their boxes are. Makes no GL calls.
     *
     * @param frameHeight pixels of the screen's frame
     * @param enabled     if not, nothing is due and nothing is in shadow
     * @param shade       of clouds
     * @param groundAway  metres from the camera to the ground nearest to it
     */
    void place(FrameSnapshot frame, int frameHeight, boolean enabled, SunShade shade, float groundAway) {
        float middle = distance * SHARE[MIDDLE];
        // It must not change on the way down, as one would see it
        boolean wide = frame.left() < AFAR && groundAway > (radius[MIDDLE] > middle ? WIDER_UNTIL : WIDER_FROM);
        radius[MIDDLE] = wide ? WIDER * middle : middle;
        Vec3f sun = frame.sunDir();
        strength = enabled ? Math.max(0, Math.min(1, (sun.y() - SUN_LOW) / (SUN_HIGH - SUN_LOW))) : 0;
        for (int i = 0; i < WHOLE; i++) due[i] = strength > 0 ? placeLayer(i, frame, frameHeight, sun, shade) : null;
        whole      = strength > 0 ? ShadowFrame.ofAllTrees(frame) : 0;
        due[WHOLE] = whole > 0 ? placeWhole(frame, frameHeight) : null;
        if (whole <= 0) keptSun = null;
    }

    /** The layer if it is to be drawn in this frame, or null if what it has is still good. */
    private ShadowFrame placeWhole(FrameSnapshot frame, int frameHeight) {
        Vec3f   sun = frame.sunDir(), place = frame.centre();
        boolean good = keptSun != null && sun.x() * keptSun.x() + sun.y() * keptSun.y() + sun.z() * keptSun.z() > WHOLE_TURNS
                && place.x() == keptPlace.x() && place.y() == keptPlace.y() && place.z() == keptPlace.z();
        if (!good) {
            keptSun   = sun;
            keptPlace = place;
            keptFor   = 0;
        }
        // Where it is seen from changes all the time. Clouds move on, so their shade must not be in it.
        ShadowFrame placed = placeLayer(WHOLE, frame, frameHeight, keptSun, SunShade.NONE);
        int         since  = keptFor++;
        return since == 0 || since == WHOLE_AGAIN ? placed : null;
    }

    /** The layer as this frame draws it, or null if it does not. Good after {@link #place}. */
    ShadowFrame due(int layer) { return due[layer]; }

    /**
     * Lets features mark where they are going to look up shadows, by {@code shadow/marks.glsl}, until {@link #draw}.
     *
     * @param all whether it is also looked up where nobody marks it
     */
    void begin(boolean all) {
        upload(strength);
        marks.begin(all);
    }

    /**
     * Marks what a picture needs as it is now. The {@code FrameData} block has to hold the view that it was drawn with.
     *
     * @param depth  a texture with the depth of what is drawn
     * @param andAir whether the air before that needs shadows too
     */
    void mark(int depth, int width, int height, boolean andAir) {
        if (strength > 0 && !marks.all()) marks.mark(depth, width, height, andAir);
    }

    /**
     * Draws the layers from whatever of {@code features} casts shadows, then makes them ready to be read.
     * Leaves the framebuffer, the viewport and {@code FrameData} changed.
     *
     * @param timer given a scope for each layer and what is in it
     */
    void draw(FrameSnapshot frame, List<RenderFeature> features, FrameUniforms uniforms, GpuTimer timer) {
        if (strength > 0) marks.finish();
        for (int i = 0; i < LAYERS; i++) {
            if (due[i] == null) continue;
            try (Profiler.Scope s = timer.scope(LAYER_NAMES[i])) {
                drawLayer(i, frame, features, uniforms, timer);
            }
        }
        glBindTextureUnit(TEXTURE_UNIT, texture);
        glBindTextureUnit(DEPTHS_UNIT, texture);
        glBindSampler(DEPTHS_UNIT, plainly);
    }

    private ShadowFrame placeLayer(int layer, FrameSnapshot frame, int frameHeight, Vec3f sun, SunShade shade) {
        Mat4f view = views[layer], projection = projections[layer];
        Vec3f camera = frame.cameraPos(), middle = frame.centre();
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
        double step = 2 * texel;
        for (int k = 0; k < 3; k++) c[k] = Math.floor(along(a, k, middle) / step) * step;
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

        float[] p = planes[layer];
        plane(p, 0, a, 0, 1, r + ox);
        plane(p, 1, a, 0, -1, r - ox);
        plane(p, 2, a, 1, 1, r + oy);
        plane(p, 3, a, 1, -1, r - oy);
        // What lies deeper would be behind the map's far face, and shades nothing that is looked up in it.
        plane(p, 4, a, 2, 1, deep + oz);
        // Across and up to 0 to 1 over the box; depth falls toward the sun.
        for (int k = 0; k < 3; k++) {
            float scale = k < 2 ? 0.5f / r : -0.5f / deep;
            for (int j = 0; j < 3; j++) rows[layer][4 * k + j] = (float) a[3 * k + j] * scale;
            rows[layer][4 * k + 3] = (float) (along(a, k, camera) - c[k]) * scale + 0.5f;
        }
        return new ShadowFrame(layer, frame, frameHeight, new Sight(p), r, (float) texel, layer == WHOLE, shade, marks, rows[layer]);
    }

    private void drawLayer(int layer, FrameSnapshot frame, List<RenderFeature> features, FrameUniforms uniforms,
                           GpuTimer timer) {
        uniforms.upload(frame, views[layer], projections[layer], 0);

        glBindFramebuffer(GL_FRAMEBUFFER, framebuffers[layer]);
        glViewport(0, 0, resolution, resolution);
        glEnable(GL_DEPTH_TEST);
        glDepthMask(true);
        glDisable(GL_BLEND);
        glClear(GL_DEPTH_BUFFER_BIT);
        if (layer == 0) marks.fill(layer, 2 * (radius[layer] + DEPTH_MARGIN));
        // What is beyond the box toward the sun still casts: it is flattened onto its face instead of cut off.
        glEnable(GL_DEPTH_CLAMP);
        glEnable(GL_POLYGON_OFFSET_FILL);
        glPolygonOffset(1.5f, 2f);
        for (int i = 0; i < features.size(); i++) {
            try (Profiler.Scope s = timer.scope(Renderer.name(features.get(i)))) {
                features.get(i).renderShadow(due[layer]);
            }
        }
        glDisable(GL_POLYGON_OFFSET_FILL);
        glDisable(GL_DEPTH_CLAMP);
    }

    private static double along(double[] axes, int axis, Vec3f p) {
        return axes[3 * axis] * p.x() + axes[3 * axis + 1] * p.y() + axes[3 * axis + 2] * p.z();
    }

    private static void plane(float[] planes, int index, double[] a, int axis, int sign, float d) {
        planes[4 * index]     = (float) (sign * a[3 * axis]);
        planes[4 * index + 1] = (float) (sign * a[3 * axis + 1]);
        planes[4 * index + 2] = (float) (sign * a[3 * axis + 2]);
        planes[4 * index + 3] = d;
    }

    /**
     * For each layer the three rows that take a camera-relative position to its texture coordinates and depth, then
     * the metres to a texel of each layer, how many pieces of {@link ShadowMarks} a layer has, how much the shadows count, and those of the
     * {@link #WHOLE} layer among them.
     */
    private void upload(float strength) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer data = stack.callocFloat(BLOCK_FLOATS);
            for (int i = 0; i < LAYERS; i++) data.put(i == WHOLE && whole <= 0 ? NOWHERE : rows[i]);
            for (int i = 0; i < LAYERS; i++) data.put(i == WHOLE && whole <= 0 ? 0 : 2 * radius[i] / resolution);
            data.put((float) resolution / ShadowMarks.PIECE).put(strength).put(whole).put(0);
            glNamedBufferSubData(block, 0, data.flip());
        }
        glBindBufferBase(GL_UNIFORM_BUFFER, BLOCK_BINDING, block);
    }
}
