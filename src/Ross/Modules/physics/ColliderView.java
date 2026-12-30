package Ross.Modules.physics;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.ColliderShader;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.lwjgl.opengl.GL45.*;

/** Draws the lines of all {@link Colliders} there are over the world, and the space in which they are needed. For looking after them only. */
final class ColliderView implements RenderFeature {

    /** Red, green and blue of the exact shapes and of simpler and simpler ones, then of the reach. */
    private static final float[][] COLOURS = {{.1f, .9f, .2f}, {.95f, .85f, .1f}, {1, .45f, .05f}, {1, .1f, .1f}};
    private static final float[]   REACH   = {.2f, .6f, 1};

    /** Colliders whose lines are sent to the graphics card in one frame, at most. */
    private static final int AT_ONCE = 12;

    /** Corners of a ring round the reach, and metres between rings. */
    private static final int    ROUND = 48;
    private static final double RINGS = 20;

    private record Lines(int array, int buffer, int corners) { }

    private final Colliders            colliders;
    private final Map<Collider, Lines> sent = new IdentityHashMap<>();

    private ColliderShader shader;
    private int            ringArray, ringBuffer;

    ColliderView(Colliders colliders) { this.colliders = colliders; }

    @Override public RenderStage stage() { return RenderStage.TRANSPARENT; }

    @Override
    public void init(GpuScope gpu) {
        shader     = gpu.own(new ColliderShader(), ColliderShader::exit);
        ringBuffer = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        ringArray  = gpu.own(array(ringBuffer), id -> glDeleteVertexArrays(id));
        gpu.own(sent, all -> {
            all.values().forEach(ColliderView::free);
            all.clear();
        });
    }

    private static int array(int buffer) {
        int id = glCreateVertexArrays();
        glEnableVertexArrayAttrib(id, 0);
        glVertexArrayAttribFormat(id, 0, 3, GL_FLOAT, false, 0);
        glVertexArrayAttribBinding(id, 0, 0);
        glVertexArrayVertexBuffer(id, 0, buffer, 0, 3 * Float.BYTES);
        return id;
    }

    private static void free(Lines lines) {
        glDeleteVertexArrays(lines.array);
        glDeleteBuffers(lines.buffer);
    }

    @Override
    public void draw(RenderFrame frame) {
        List<Collider> all = Colliders.seen() ? colliders.shown() : List.of();
        send(all);
        if (all.isEmpty()) return;

        Vec3f camera = frame.view().cameraPos();
        shader.startShader();
        glEnable(GL_DEPTH_TEST);
        glDepthMask(false);
        for (Collider each : all) {
            Lines lines = sent.get(each);
            if (lines == null) continue;
            shader.load((float) (each.lineX() - camera.x()), -camera.y(), (float) (each.lineZ() - camera.z()),
                    COLOURS[Math.min(each.level(), COLOURS.length - 1)]);
            glBindVertexArray(lines.array);
            glDrawArrays(GL_LINES, 0, lines.corners);
        }
        Reach reach = colliders.reach();
        if (reach != null && reach.speed() > 1) drawReach(reach, camera);
        glBindVertexArray(0);
        glDisable(GL_DEPTH_TEST);
        shader.stopShader();
    }

    private void send(List<Collider> all) {
        if (!sent.isEmpty()) {
            Set<Collider> still = Collections.newSetFromMap(new IdentityHashMap<>());
            still.addAll(all);
            for (Iterator<Map.Entry<Collider, Lines>> i = sent.entrySet().iterator(); i.hasNext(); ) {
                Map.Entry<Collider, Lines> entry = i.next();
                if (still.contains(entry.getKey())) continue;
                free(entry.getValue());
                i.remove();
            }
        }
        int left = AT_ONCE;
        for (Collider each : all) {
            if (left == 0) return;
            if (sent.containsKey(each)) continue;
            float[] corners = each.lines().get();
            int     buffer  = glCreateBuffers();
            glNamedBufferStorage(buffer, corners, 0);
            sent.put(each, new Lines(array(buffer), buffer, corners.length / 3));
            left--;
        }
    }

    /** Rings round the line of the reach, the first where the camera is. */
    private void drawReach(Reach reach, Vec3f camera) {
        double length = Math.sqrt(reach.alongX() * reach.alongX() + reach.alongY() * reach.alongY() + reach.alongZ() * reach.alongZ());
        if (length < 1) return;
        double fx = reach.alongX() / length, fy = reach.alongY() / length, fz = reach.alongZ() / length;
        // two directions across it
        double ax = Math.abs(fy) < 0.9 ? -fz : 0, ay = Math.abs(fy) < 0.9 ? 0 : fz, az = Math.abs(fy) < 0.9 ? fx : -fy;
        double a = Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= a;
        ay /= a;
        az /= a;
        double bx = fy * az - fz * ay, by = fz * ax - fx * az, bz = fx * ay - fy * ax;
        int     rings = Math.min(60, (int) (length / RINGS) + 2);
        float[] out   = new float[rings * ROUND * 6];
        int     n     = 0;
        for (int ring = 0; ring < rings; ring++) {
            double t = (double) ring / (rings - 1);
            for (int i = 0; i < ROUND * 2; i++) {
                double turn = 2 * Math.PI * ((i + 1) / 2) / ROUND, c = Math.cos(turn) * reach.thick(), s = Math.sin(turn) * reach.thick();
                out[n++] = (float) (reach.x() - camera.x() + reach.alongX() * t + ax * c + bx * s);
                out[n++] = (float) (reach.y() - camera.y() + reach.alongY() * t + ay * c + by * s);
                out[n++] = (float) (reach.z() - camera.z() + reach.alongZ() * t + az * c + bz * s);
            }
        }
        glNamedBufferData(ringBuffer, out, GL_STREAM_DRAW);
        shader.load(0, 0, 0, REACH);
        glBindVertexArray(ringArray);
        glDrawArrays(GL_LINES, 0, n / 3);
    }
}
