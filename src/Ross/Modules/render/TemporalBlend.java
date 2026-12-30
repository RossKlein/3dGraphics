package Ross.Modules.render;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.shaders.TemporalShader;
import Ross.Modules.view.FrameSnapshot;

import static org.lwjgl.opengl.GL33.*;

/**
 * Blends every frame into those before it, so that what is thinner than a pixel stays put instead of flickering. For that
 * each frame has to be drawn with {@link #shifted} in place of its projection, and with {@link #turn}.
 *
 * <p>Belongs to {@link Smoothing}. GL thread only.
 */
final class TemporalBlend {

    /** Frames after which the shifts repeat, and the thresholds of {@code common/dither.glsl} too. */
    private static final int FRAMES = 8;

    /** Metres of the camera's move in one frame from which on it is taken to have been put elsewhere. */
    private static final float JUMP = 100f;
    /** And how many more for each metre above the sea: from high up even a fast dive changes little in the picture. */
    private static final float JUMP_HIGHER = .1f;

    private final TemporalShader shader = new TemporalShader();
    private final FullscreenQuad quad;
    private final Framebuffer[]  blends = new Framebuffer[2];    // written in turn; null until needed
    private int           frame;
    private float         zoomBefore = 1;                        // of its sky
    private FrameSnapshot before;                                // whose blend is in the one written last, or null

    TemporalBlend(FullscreenQuad quad) { this.quad = quad; }

    /** Whether a camera that was at the one place and is now at the other has been put there. True if there is no first. */
    static boolean jumped(Vec3f then, Vec3f now) {
        if (then == null) return true;
        float x = now.x() - then.x(), y = now.y() - then.y(), z = now.z() - then.z();
        float most = JUMP + JUMP_HIGHER * Math.max(0, Math.max(then.y(), now.y()));
        return x * x + y * y + z * z > most * most;
    }

    /** What was before is not to show in the next frame. */
    void forget() { before = null; }

    void resize() {
        for (int i = 0; i < blends.length; i++) {
            if (blends[i] != null) blends[i].dispose();
            blends[i] = null;
        }
        forget();
    }

    /** The frame's projection, shifted by this frame's part of a pixel. */
    Mat4f shifted(FrameSnapshot view, int width, int height) {
        Mat4f shifted = new Mat4f();
        shifted.set(view.projection());
        // What is multiplied by depth stays the same all over the picture after the division by it.
        shifted.m02(-2 * shiftX() / width);
        shifted.m12(-2 * shiftY() / height);
        return shifted;
    }

    /** Of 64, how far this frame's thresholds are turned on, so that over time every pixel has them all. */
    int turn() {
        return Integer.reverse(frame % FRAMES) >>> 29 << 3;
    }

    // Halton's points, which are spread evenly however many of them there are.
    private float shiftX() { return halton(frame % FRAMES + 1, 2) - 0.5f; }
    private float shiftY() { return halton(frame % FRAMES + 1, 3) - 0.5f; }

    private static float halton(int index, int base) {
        float result = 0, share = 1;
        for (int i = index; i > 0; i /= base) {
            share  /= base;
            result += share * (i % base);
        }
        return result;
    }

    /**
     * Ends the frame that {@link #shifted} was asked for. The {@code FrameData} block has to hold its camera.
     *
     * @param picture a texture with the frame's colours, and in the alpha how fast things move by themselves, see
     *                {@code common/speed.glsl}, as {@code depth} has its depth
     * @param seconds since the previous frame
     * @param skyZoom see {@link RenderFeature#skyZoom}
     * @return where the blend is
     */
    Framebuffer run(FrameSnapshot view, int picture, int depth, int width, int height, double seconds, float skyZoom) {
        Framebuffer to = blends[frame & 1], from = blends[~frame & 1];
        if (to == null) to = blends[frame & 1] = new Framebuffer(width, height);

        to.bind();
        glViewport(0, 0, width, height);
        shader.startShader();
        shader.setShift(shiftX(), shiftY());
        shader.setSkyZoom(skyZoom, zoomBefore);
        Vec3f now  = view.cameraPos();
        Vec3f then = before == null ? now : before.cameraPos();
        float x = now.x() - then.x(), y = now.y() - then.y(), z = now.z() - then.z();
        if (before == null || from == null || jumped(then, now)) {
            shader.setNoneBefore();
        } else {
            shader.setBefore(before.view(), before.projection(), x, y, z, (float) seconds);
            glActiveTexture(GL_TEXTURE2);
            glBindTexture(GL_TEXTURE_2D, from.getColorTexture());
        }
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, depth);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, picture);
        quad.draw();
        shader.stopShader();

        before     = view;
        zoomBefore = skyZoom;
        // Kept even at the wrap of FRAMES, as the two blends take turns by it too.
        frame = (frame + 1) % (2 * FRAMES);
        return to;
    }
}
