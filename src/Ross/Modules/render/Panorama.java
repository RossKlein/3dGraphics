package Ross.Modules.render;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.profile.Profiler;
import Ross.Modules.view.FrameSnapshot;

import java.util.List;

import static org.lwjgl.opengl.GL45.*;

/**
 * What stands around the water next to the camera, seen from just above that water in all directions and kept: so the water can mirror trees
 * that are not on the screen, as when one looks down on it, see {@code common/panorama.glsl}.
 *
 * <p>There are two of them. While the latest is shown the next is drawn, one side to a frame, once the camera has come to other water or
 * the latest is old; then it takes over bit by bit. There is none far from water: from there all that is mirrored is on the screen.
 *
 * <p>Lives as long as the {@link Renderer}. GL thread only.
 */
final class Panorama {

    // As res/shaders/common/panorama.glsl has them.
    private static final int LIGHT_UNIT = 20, DISTANCE_UNIT = 21, BLOCK_BINDING = 6, BLOCK_FLOATS = 12;

    /** Texels along a side, and how many ever smaller and softer versions there are of it. */
    private static final int   TEXELS = 512, LEVELS = 5;
    /** Metres above the water that it is seen from, and to the nearest thing that is seen. */
    private static final float ABOVE = 1.5f, NEAR = .4f;
    /** Metres from the camera to water over which it fades out. */
    private static final float CLOSE = 45, FAR = 60;
    /** Metres to other water and seconds after which it is drawn anew. */
    private static final float ANEW = 8, LASTS = 6;
    /** Seconds in which the next takes over. */
    private static final float TAKES_OVER = .6f;
    /** Metres that stand for the sky. */
    private static final float NOTHING = 60_000;

    /** The sides of a cube map: which layer, where it looks and where up is in it. The one that looks down shows only water and is left out. */
    private static final int[]     SIDES = {0, 1, 2, 4, 5};
    private static final float[][] LOOKS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final float[][] UPS   = {{0, -1, 0}, {0, -1, 0}, {0, 0, 1}, {0, -1, 0}, {0, -1, 0}};

    private final Mat4f projection = new Mat4f().infinitePerspective(90, 1, NEAR);
    private final int   light, distance, target, block;

    /** Where each of the two is seen from, in the world. */
    private final Vec3f[] places = {new Vec3f(), new Vec3f()};
    /** Which is shown, or -1; and the side that is drawn next of the other, or -1. */
    private int   latest = -1, side = -1;
    private boolean hasOlder;
    /** Seconds since the latest was finished, and how much of it is there. */
    private float age, share = 1;
    private float strength;
    private PanoramaFrame due;
    private Mat4f         dueView;

    Panorama() {
        light    = cubes(LEVELS, GL_RGBA16F, GL_LINEAR_MIPMAP_LINEAR, GL_LINEAR);
        distance = cubes(1, GL_R16F, GL_NEAREST, GL_NEAREST);
        int depth = glCreateRenderbuffers();
        glNamedRenderbufferStorage(depth, GL_DEPTH_COMPONENT32F, TEXELS, TEXELS);
        target = glCreateFramebuffers();
        glNamedFramebufferRenderbuffer(target, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
        glNamedFramebufferDrawBuffers(target, new int[] {GL_COLOR_ATTACHMENT0, GL_COLOR_ATTACHMENT1});
        block = glCreateBuffers();
        glNamedBufferStorage(block, (long) BLOCK_FLOATS * Float.BYTES, GL_DYNAMIC_STORAGE_BIT);
        glEnable(GL_TEXTURE_CUBE_MAP_SEAMLESS);
        for (int layer = 0; layer < 12; layer++) clear(layer);
    }

    private static int cubes(int levels, int format, int smaller, int larger) {
        int id = glCreateTextures(GL_TEXTURE_CUBE_MAP_ARRAY);
        glTextureStorage3D(id, levels, format, TEXELS, TEXELS, 12);
        glTextureParameteri(id, GL_TEXTURE_MIN_FILTER, smaller);
        glTextureParameteri(id, GL_TEXTURE_MAG_FILTER, larger);
        return id;
    }

    private void clear(int layer) {
        glNamedFramebufferTextureLayer(target, GL_COLOR_ATTACHMENT0, light, 0, layer);
        glNamedFramebufferTextureLayer(target, GL_COLOR_ATTACHMENT1, distance, 0, layer);
        glClearNamedFramebufferfv(target, GL_COLOR, 0, new float[] {0, 0, 0, 0});
        glClearNamedFramebufferfv(target, GL_COLOR, 1, new float[] {NOTHING, 0, 0, 0});
        glClearNamedFramebufferfv(target, GL_DEPTH, 0, new float[] {1});
    }

    /**
     * Decides what is to be drawn of it in this frame.
     *
     * @param water the place on water that is nearest to the camera, in the world, or null
     */
    void place(FrameSnapshot frame, Vec3f water, double seconds) {
        due      = null;
        age     += (float) seconds;
        share    = Math.min(1, share + (float) seconds / TAKES_OVER);
        Vec3f camera = frame.cameraPos();
        float t = water == null ? 1 : Math.min(1, Math.max(0, (away(camera, water) - CLOSE) / (FAR - CLOSE)));
        strength = 1 - t * t * (3 - 2 * t);
        if (strength <= 0) {
            side   = -1;
            // It may be of another world.
            latest = water == null ? -1 : latest;
            return;
        }
        Vec3f above = new Vec3f(water.x(), water.y() + ABOVE, water.z());
        if (side < 0 && share >= 1 && (latest < 0 || age > LASTS || away(above, places[latest]) > ANEW)) {
            side = 0;
            places[next()] = above;
        }
        if (side < 0) return;
        Vec3f from = relative(places[next()], camera);
        Mat4f turn = turn(LOOKS[side], UPS[side]);
        due     = new PanoramaFrame(frame, Sight.of(turn, projection, from.x(), from.y(), from.z()), from.x(), from.y(), from.z());
        dueView = moved(turn, from);
    }

    /** The side to be drawn in this frame, or null. */
    PanoramaFrame due() { return due; }

    /** Draws what is due and makes all ready to be read. Leaves the view of the uniforms, the framebuffer and the viewport changed. */
    void draw(FrameSnapshot frame, List<RenderFeature> features, FrameUniforms uniforms, GpuTimer timer) {
        if (due != null) {
            clear(6 * next() + SIDES[side]);
            uniforms.upload(frame, dueView, projection, 0);
            glBindFramebuffer(GL_FRAMEBUFFER, target);
            glViewport(0, 0, TEXELS, TEXELS);
            RenderStage.OPAQUE.begin();
            for (int i = 0; i < features.size(); i++) {
                try (Profiler.Scope s = timer.scope(Renderer.name(features.get(i)))) {
                    features.get(i).renderPanorama(due);
                }
            }
            if (++side == SIDES.length) {
                glGenerateTextureMipmap(light);
                hasOlder = latest >= 0;
                latest   = next();
                side     = -1;
                age      = 0;
                share    = 0;
            }
        }
        upload(frame.cameraPos());
        glBindBufferBase(GL_UNIFORM_BUFFER, BLOCK_BINDING, block);
        glBindTextureUnit(LIGHT_UNIT, light);
        glBindTextureUnit(DISTANCE_UNIT, distance);
    }

    private int next() { return latest < 0 ? 0 : 1 - latest; }

    private void upload(Vec3f camera) {
        float[] data = new float[BLOCK_FLOATS];
        if (latest >= 0) {
            put(data, 0, relative(places[latest], camera), strength);
            put(data, 4, relative(places[1 - latest], camera), hasOlder ? strength : 0);
            data[8] = latest;
            data[9] = share;
        }
        glNamedBufferSubData(block, 0, data);
    }

    private static void put(float[] data, int at, Vec3f place, float w) {
        data[at]     = place.x();
        data[at + 1] = place.y();
        data[at + 2] = place.z();
        data[at + 3] = w;
    }

    private static Vec3f relative(Vec3f place, Vec3f camera) {
        return new Vec3f(place.x() - camera.x(), place.y() - camera.y(), place.z() - camera.z());
    }

    private static float away(Vec3f one, Vec3f two) {
        Vec3f d = relative(one, two);
        return (float) Math.sqrt(d.x() * d.x() + d.y() * d.y() + d.z() * d.z());
    }

    private static Mat4f turn(float[] look, float[] up) {
        float[] right = {look[1] * up[2] - look[2] * up[1], look[2] * up[0] - look[0] * up[2], look[0] * up[1] - look[1] * up[0]};
        Mat4f   m = new Mat4f().identity();
        m.m00(right[0]); m.m01(right[1]); m.m02(right[2]);
        m.m10(up[0]);    m.m11(up[1]);    m.m12(up[2]);
        m.m20(-look[0]); m.m21(-look[1]); m.m22(-look[2]);
        return m;
    }

    /** The same view from another place than the camera's. */
    private static Mat4f moved(Mat4f turn, Vec3f from) {
        Mat4f m = new Mat4f().identity();
        m.set(turn);
        m.m03(-(turn.m00() * from.x() + turn.m01() * from.y() + turn.m02() * from.z()));
        m.m13(-(turn.m10() * from.x() + turn.m11() * from.y() + turn.m12() * from.z()));
        m.m23(-(turn.m20() * from.x() + turn.m21() * from.y() + turn.m22() * from.z()));
        return m;
    }
}
