package Ross.Modules.render;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.weather.Air;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL33.*;

/**
 * The uniform buffer behind the {@code FrameData} block of
 * {@code res/shaders/common/frame.glsl}.  All calls belong on the GL thread.
 */
final class FrameUniforms {

    private static final int BINDING = 0;
    private static final int FLOATS  = 64;   // 256 bytes of std140

    private final int buffer;
    private boolean clouded;
    private Surroundings around;

    FrameUniforms() {
        buffer = glGenBuffers();
        glBindBuffer(GL_UNIFORM_BUFFER, buffer);
        glBufferData(GL_UNIFORM_BUFFER, (long) FLOATS * Float.BYTES, GL_DYNAMIC_DRAW);
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
    }

    /** Whether the shade of clouds is there to be looked up, see {@code common/cloudshade.glsl}. */
    void setClouded(boolean clouded) { this.clouded = clouded; }

    /** The map of what is around that {@code common/surroundings.glsl} looks up, or null if there is none. */
    void setAround(Surroundings around) { this.around = around; }

    /** Replaces the block's contents and binds it for the draws that follow. */
    void upload(FrameSnapshot f) {
        upload(f, f.view(), f.projection(), 0);
    }

    /**
     * As {@link #upload(FrameSnapshot)}, seen through another view: positions stay relative to the same camera.
     *
     * @param ditherTurn of 64, how far the thresholds of {@code common/dither.glsl} are turned on
     */
    void upload(FrameSnapshot f, Mat4f view, Mat4f projection, int ditherTurn) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer data = stack.mallocFloat(FLOATS);
            view.get(data.slice(0, 16));
            projection.get(data.slice(16, 16));
            // std140 aligns each vec3 to four floats; a scalar fills the fourth.
            put(data, 32, f.cameraPos(), f.timeOfDay());
            put(data, 36, f.sunDir(),    f.sunIntensity());
            put(data, 40, f.sunColor(),  f.hazeStart());
            data.put(44, f.sunScreenX())
                .put(45, f.sunScreenY())
                .put(46, f.hazeDensity())
                .put(47, f.aspect())
                .put(48, Float.intBitsToFloat(ditherTurn));
            Air air = f.air();
            data.put(49, air.seconds()).put(50, air.driftX()).put(51, air.driftZ())
                .put(52, air.windX()).put(53, air.windZ()).put(54, air.wind()).put(55, clouded ? 1 : 0)
                .put(56, air.cover()).put(57, air.tall()).put(58, air.wisps()).put(59, air.waves())
                .put(60, f.hazeBend())
                .put(61, around == null ? 0 : 1 / around.across())
                .put(62, around == null ? 0 : around.x()).put(63, around == null ? 0 : around.z());

            glBindBuffer(GL_UNIFORM_BUFFER, buffer);
            glBufferSubData(GL_UNIFORM_BUFFER, 0, data);
            glBindBuffer(GL_UNIFORM_BUFFER, 0);
        }
        // Every frame, since other code may have taken the binding point.
        glBindBufferBase(GL_UNIFORM_BUFFER, BINDING, buffer);
    }

    private static void put(FloatBuffer data, int at, Vec3f v, float w) {
        data.put(at, v.x()).put(at + 1, v.y()).put(at + 2, v.z()).put(at + 3, w);
    }
}
