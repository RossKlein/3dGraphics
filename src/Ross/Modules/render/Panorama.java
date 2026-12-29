package Ross.Modules.render;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.profile.Profiler;
import Ross.Modules.view.FrameSnapshot;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.lwjgl.opengl.GL45.*;

/**
 * What stands around the water near the camera: for each patch of it a picture in all directions, seen from just above the water, and kept. So
 * water can mirror trees that are not on the screen, as when one looks down on it, or of which only the tops are, as from high above; see
 * {@code common/panorama.glsl}.
 *
 * <p>One side of one picture is drawn in a frame at the most: first for patches that have none, the nearest first, then anew for those whose
 * light is no longer right. A new picture takes over from the one before bit by bit.
 *
 * <p>Lives as long as the {@link Renderer}. GL thread only.
 */
final class Panorama {

    // As res/shaders/common/panorama.glsl has them.
    private static final int LIGHT_UNIT = 20, DISTANCE_UNIT = 21, MAP_UNIT = 22, PICTURES_UNIT = 23, BLOCK_BINDING = 6, BLOCK_FLOATS = 4;

    /** Texels along a side, and how many ever smaller and softer versions there are of it. */
    private static final int   TEXELS = 320, LEVELS = 5;
    /** Patches that have a picture at the most, and room for pictures: some more, for those that are drawn anew or fade out. */
    private static final int   MOST = 56, ROOM = MOST + 4;
    /** Metres above the water that it is seen from, and to the nearest thing that is seen. */
    private static final float ABOVE = 1.5f, NEAR = .4f;
    /** Metres from the camera to which patches have one, and that those out of sight count as further away. */
    private static final float FAR = 420, UNSEEN = 150;
    /** The cosine of the angle from where the camera looks within which they count as in sight, somewhat wider than the screen. */
    private static final float IN_SIGHT = .45f;
    /** Seconds after which it is drawn anew, less within so many metres of the camera, and the cosine of how far the sun moves until then. */
    private static final float LASTS = 30, LASTS_CLOSE = 8, CLOSE = 60, SUN_MOVED = (float) Math.cos(Math.toRadians(1.5));
    /** Seconds in which the next takes over. */
    private static final float TAKES_OVER = .6f;
    /** Metres that stand for the sky. */
    private static final float NOTHING = 60_000;

    /** The map of which picture is the nearest: places along a side, metres between them, and to a picture at the most. */
    private static final int   MAP = 64, MAP_METRES = 16;
    private static final float MAP_REACH = 235;

    /** The sides of a cube map: which layer, where it looks and where up is in it. The one that looks down shows only water and is left out. */
    private static final int[]     SIDES = {0, 1, 2, 4, 5};
    private static final float[][] LOOKS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final float[][] UPS   = {{0, -1, 0}, {0, -1, 0}, {0, 0, 1}, {0, -1, 0}, {0, -1, 0}};

    /** A patch with its picture. */
    private static final class Picture {
        final Mirror mirror;
        final Vec3f  from;
        /** Where it is and where the one before, or -1. */
        int   layer = -1, older = -1;
        /** Seconds since it was finished, and how much of it has taken over. */
        float age, share;
        Vec3f sun;

        Picture(Mirror mirror) {
            this.mirror = mirror;
            from = new Vec3f(mirror.place().x(), mirror.place().y() + ABOVE, mirror.place().z());
        }
    }

    private final Mat4f projection = new Mat4f().infinitePerspective(90, 1, NEAR);
    private final int   light, distance, depth, target, block, map, table;
    /** The six sides of each layer of {@link #light} alone. Made only once, as the driver stops for some 40 ms when it is asked for one in flight. */
    private final int[] whole = new int[ROOM];

    private final List<Picture> pictures = new ArrayList<>();
    /** The nearest patches, first the one that needs a picture most. */
    private final List<Mirror>  wanted = new ArrayList<>();
    /** What is being drawn, into which layer, and which side is next. */
    private Picture making;
    private int     layer, side;

    /** The middle of the map in the world, and whether it has to be made anew. */
    private double  middleX, middleZ;
    private boolean changed = true;

    private PanoramaFrame due;
    private Mat4f         dueView;

    Panorama() {
        light    = cubes(LEVELS, GL_RGBA8, GL_LINEAR_MIPMAP_LINEAR, GL_LINEAR);
        for (int i = 0; i < ROOM; i++) {
            whole[i] = glGenTextures();
            glTextureView(whole[i], GL_TEXTURE_CUBE_MAP, light, GL_RGBA8, 0, LEVELS, 6 * i, 6);
        }
        distance = cubes(1, GL_R16F, GL_NEAREST, GL_NEAREST);
        map      = table(GL_R8UI, MAP, MAP);
        table    = table(GL_RGBA32F, ROOM, 2);
        depth    = table(GL_DEPTH_COMPONENT32F, TEXELS, TEXELS);
        target   = glCreateFramebuffers();
        glNamedFramebufferTexture(target, GL_DEPTH_ATTACHMENT, depth, 0);
        glNamedFramebufferDrawBuffers(target, new int[] {GL_COLOR_ATTACHMENT0, GL_COLOR_ATTACHMENT1});
        block = glCreateBuffers();
        glNamedBufferStorage(block, (long) BLOCK_FLOATS * Float.BYTES, GL_DYNAMIC_STORAGE_BIT);
        glEnable(GL_TEXTURE_CUBE_MAP_SEAMLESS);
        for (int i = 0; i < 6 * ROOM; i++) clear(i);
    }

    private static int cubes(int levels, int format, int smaller, int larger) {
        int id = glCreateTextures(GL_TEXTURE_CUBE_MAP_ARRAY);
        glTextureStorage3D(id, levels, format, TEXELS, TEXELS, 6 * ROOM);
        glTextureParameteri(id, GL_TEXTURE_MIN_FILTER, smaller);
        glTextureParameteri(id, GL_TEXTURE_MAG_FILTER, larger);
        return id;
    }

    private static int table(int format, int width, int height) {
        int id = glCreateTextures(GL_TEXTURE_2D);
        glTextureStorage2D(id, 1, format, width, height);
        glTextureParameteri(id, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTextureParameteri(id, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        return id;
    }

    private void clear(int side) {
        glNamedFramebufferTextureLayer(target, GL_COLOR_ATTACHMENT0, light, 0, side);
        glNamedFramebufferTextureLayer(target, GL_COLOR_ATTACHMENT1, distance, 0, side);
        glClearNamedFramebufferfv(target, GL_COLOR, 0, new float[] {0, 0, 0, 0});
        glClearNamedFramebufferfv(target, GL_COLOR, 1, new float[] {NOTHING, 0, 0, 0});
        glClearNamedFramebufferfv(target, GL_DEPTH, 0, new float[] {1});
    }

    // ---- Which is drawn ----------------------------------------------------

    /** Decides what is to be drawn in this frame. */
    void place(FrameSnapshot frame, List<Mirror> mirrors, double seconds) {
        due = null;
        Vec3f camera = frame.cameraPos();
        // Those out of reach go, also when the world is another.
        changed |= pictures.removeIf(picture -> !has(mirrors, picture.mirror));
        if (making != null && !has(mirrors, making.mirror)) making = null;
        for (Picture picture : pictures) {
            picture.age  += (float) seconds;
            picture.share = Math.min(1, picture.share + (float) seconds / TAKES_OVER);
            if (picture.share >= 1) picture.older = -1;
        }
        want(mirrors, frame);
        if (making == null) begin(frame);
        if (making == null) return;
        Vec3f from = relative(making.from, camera);
        Mat4f turn = turn(LOOKS[side], UPS[side]);
        due     = new PanoramaFrame(frame, Sight.of(turn, projection, from.x(), from.y(), from.z()), from.x(), from.y(), from.z());
        dueView = moved(turn, from);
    }

    private static boolean has(List<Mirror> mirrors, Mirror mirror) {
        for (int i = 0; i < mirrors.size(); i++) if (mirrors.get(i) == mirror) return true;
        return false;
    }

    private void want(List<Mirror> mirrors, FrameSnapshot frame) {
        Vec3f  camera = frame.cameraPos();
        Mat4f  view   = frame.view();
        long[] order = new long[mirrors.size()];
        int    count = 0;
        for (int i = 0; i < mirrors.size(); i++) {
            float away = away(camera, mirrors.get(i).place());
            if (away >= FAR) continue;
            Vec3f   to   = relative(mirrors.get(i).place(), camera);
            boolean seen = -(view.m20() * to.x() + view.m21() * to.y() + view.m22() * to.z()) > IN_SIGHT * away;
            order[count++] = (long) (seen ? away : away + UNSEEN) << 32 | i;
        }
        Arrays.sort(order, 0, count);
        wanted.clear();
        for (int i = 0; i < Math.min(count, MOST); i++) wanted.add(mirrors.get((int) order[i]));
    }

    private void begin(FrameSnapshot frame) {
        Picture next = null;
        for (int i = 0; i < wanted.size() && next == null; i++) if (of(wanted.get(i)) == null) next = new Picture(wanted.get(i));
        for (int i = 0; i < wanted.size() && next == null; i++) {
            Picture picture = of(wanted.get(i));
            float   lasts   = away(frame.cameraPos(), picture.from) < CLOSE ? LASTS_CLOSE : LASTS;
            if (picture.share >= 1 && (picture.age > lasts || new Vec3f().dot(picture.sun, frame.sunDir()) < SUN_MOVED)) next = picture;
        }
        if (next == null) return;
        layer = free();
        if (layer < 0) return;
        making = next;
        side   = 0;
    }

    private Picture of(Mirror mirror) {
        for (int i = 0; i < pictures.size(); i++) if (pictures.get(i).mirror == mirror) return pictures.get(i);
        return null;
    }

    /** A layer that nothing is in, for which one that is no longer wanted may have to go; or -1. */
    private int free() {
        boolean[] taken = new boolean[ROOM];
        for (Picture picture : pictures) {
            taken[picture.layer] = true;
            if (picture.older >= 0) taken[picture.older] = true;
        }
        for (int i = 0; i < ROOM; i++) if (!taken[i]) return i;
        for (int i = 0; i < pictures.size(); i++) {
            if (has(wanted, pictures.get(i).mirror)) continue;
            changed = true;
            return pictures.remove(i).layer;
        }
        return -1;
    }

    // ---- Drawing -----------------------------------------------------------

    /** The side to be drawn in this frame, or null. */
    PanoramaFrame due() { return due; }

    /**
     * Marks the shadows that {@link #draw} is going to look up, by drawing the depth of what is due. Leaves the view of the uniforms, the
     * framebuffer and the viewport changed.
     */
    void mark(FrameSnapshot frame, List<RenderFeature> features, FrameUniforms uniforms, GpuTimer timer, ShadowMap shadows) {
        if (due == null) return;
        clear(6 * layer + SIDES[side]);
        glColorMask(false, false, false, false);
        drawAll(frame, features, uniforms, timer, true);
        glColorMask(true, true, true, true);
        shadows.mark(depth, TEXELS, TEXELS, false);
    }

    /** Draws what is due, after {@link #mark}, and makes all ready to be read. Leaves the same changed. */
    void draw(FrameSnapshot frame, List<RenderFeature> features, FrameUniforms uniforms, GpuTimer timer) {
        if (due != null) {
            // By the same shaders, so everything is at the very same depth.
            glDepthFunc(GL_LEQUAL);
            drawAll(frame, features, uniforms, timer, false);
            glDepthFunc(GL_LESS);
            glDepthMask(true);
            if (++side == SIDES.length) finish(frame);
        }
        upload(frame.cameraPos());
        glBindBufferBase(GL_UNIFORM_BUFFER, BLOCK_BINDING, block);
        glBindTextureUnit(LIGHT_UNIT, light);
        glBindTextureUnit(DISTANCE_UNIT, distance);
        glBindTextureUnit(MAP_UNIT, map);
        glBindTextureUnit(PICTURES_UNIT, table);
    }

    private void drawAll(FrameSnapshot frame, List<RenderFeature> features, FrameUniforms uniforms, GpuTimer timer, boolean depthToo) {
        uniforms.upload(frame, dueView, projection, 0);
        glBindFramebuffer(GL_FRAMEBUFFER, target);
        glViewport(0, 0, TEXELS, TEXELS);
        RenderStage.OPAQUE.begin();
        glDepthMask(depthToo);
        for (int i = 0; i < features.size(); i++) {
            try (Profiler.Scope s = timer.scope(Renderer.name(features.get(i)))) {
                features.get(i).renderPanorama(due);
            }
        }
    }

    private void finish(FrameSnapshot frame) {
        glGenerateTextureMipmap(whole[layer]);
        if (making.layer < 0) {
            pictures.add(making);
            changed = true;
        }
        making.older = making.layer;
        making.layer = layer;
        making.age   = 0;
        making.share = 0;
        making.sun   = new Vec3f(frame.sunDir());
        making       = null;
    }

    private void upload(Vec3f camera) {
        if (changed || Math.abs(camera.x() - middleX) > 4 * MAP_METRES || Math.abs(camera.z() - middleZ) > 4 * MAP_METRES) {
            changed = false;
            middleX = Math.rint(camera.x() / MAP_METRES) * MAP_METRES;
            middleZ = Math.rint(camera.z() / MAP_METRES) * MAP_METRES;
            makeMap();
        }
        float[] data = new float[2 * ROOM * 4];
        for (int i = 0; i < pictures.size(); i++) {
            Picture picture = pictures.get(i);
            data[4 * i]     = (float) (picture.from.x() - middleX);
            data[4 * i + 1] = picture.from.y();
            data[4 * i + 2] = (float) (picture.from.z() - middleZ);
            data[4 * i + 3] = picture.share;
            data[4 * (ROOM + i)]     = picture.layer;
            data[4 * (ROOM + i) + 1] = picture.older;
        }
        glTextureSubImage2D(table, 0, 0, 0, ROOM, 2, GL_RGBA, GL_FLOAT, data);
        glNamedBufferSubData(block, 0, new float[] {(float) (middleX - camera.x()), (float) (middleZ - camera.z()), pictures.isEmpty() ? 0 : 1, 0});
    }

    /** Writes for each place the number of the nearest picture and 1, or 0 where none is near. */
    private void makeMap() {
        ByteBuffer near = BufferUtils.createByteBuffer(MAP * MAP);
        for (int z = 0; z < MAP; z++) {
            for (int x = 0; x < MAP; x++) {
                double atX = middleX + (x + .5 - MAP / 2.0) * MAP_METRES, atZ = middleZ + (z + .5 - MAP / 2.0) * MAP_METRES, least = MAP_REACH * MAP_REACH;
                int    best = -1;
                for (int i = 0; i < pictures.size(); i++) {
                    double toX = pictures.get(i).from.x() - atX, toZ = pictures.get(i).from.z() - atZ, away = toX * toX + toZ * toZ;
                    if (away >= least) continue;
                    least = away;
                    best  = i;
                }
                near.put(z * MAP + x, (byte) (best + 1));
            }
        }
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTextureSubImage2D(map, 0, 0, 0, MAP, MAP, GL_RED_INTEGER, GL_UNSIGNED_BYTE, near);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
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
