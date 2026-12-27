package Ross.Instance.features.sea;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.FullscreenQuad;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.SeaShader;

import static org.lwjgl.opengl.GL45.*;

/**
 * The sea at height 0, with {@link Waves}. Its surface is a round grid about the camera that reaches the horizon, finer the nearer it is. It is
 * drawn from the inside out and writes depth, so that of waves behind each other only the first is seen, although one sees through it.
 *
 * <p>Water that runs over the beach is drawn first, with the triangles of the ground a little above it, so that no bump comes through.
 *
 * <p>From under water there is no surface: one quad over the whole picture lays the water between the camera and the solid world.
 */
public final class SeaRenderer implements RenderFeature {

    // Fixed by layout qualifiers in the GLSL.
    private static final int DEPTH_UNIT = 5;

    private static final int PATCH = SeaShader.PATCH, SECTORS = SeaShader.SECTORS, VERTS = PATCH + 1;
    /** The grid is as fine as if seen from at least this high, metres. */
    private static final float LOWEST = 1.5f;
    /** Metres to its last row but one. */
    private static final float REACH = 60_000;
    /** The most that waves rise or fall, metres. */
    private static final float WAVES = 60;

    private static final int MOST_PATCHES = SECTORS * patches(LOWEST);

    private final DrawnGround ground;
    private final int[] seen = new int[2 * MOST_PATCHES];

    private Waves          waves;
    private SeaShader      surface, wash, below;
    private FullscreenQuad quad;
    private int            grid, corners, instances;

    private static final int COAST_SIDE = DrawnGround.COAST_SQUARE;
    private final int[] coast = new int[3 * DrawnGround.COAST_SQUARES];
    private int         coastGrid, coastInstances;

    /** @param ground whose depth calms the waves, and whose shore others run up to */
    public SeaRenderer(DrawnGround ground) { this.ground = ground; }

    @Override public RenderStage stage() { return RenderStage.TRANSPARENT; }

    @Override
    public void init(GpuScope gpu) {
        waves   = new Waves(gpu);
        surface = gpu.own(SeaShader.surface(), SeaShader::exit);
        wash    = gpu.own(SeaShader.wash(), SeaShader::exit);
        below   = gpu.own(SeaShader.below(), SeaShader::exit);
        quad    = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);

        short[] order = new short[PATCH * PATCH * 6];
        int     n     = 0;
        for (int row = 0; row < PATCH; row++) {
            for (int column = 0; column < PATCH; column++) {
                int a = row * VERTS + column, b = a + 1, c = a + VERTS, d = c + 1;
                for (int corner : new int[] {a, b, c, b, d, c}) order[n++] = (short) corner;
            }
        }
        corners   = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        instances = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        grid      = gpu.own(glCreateVertexArrays(), id -> glDeleteVertexArrays(id));
        glNamedBufferData(corners, order, GL_STATIC_DRAW);
        glVertexArrayElementBuffer(grid, corners);
        glVertexArrayVertexBuffer(grid, 0, instances, 0, 2 * Integer.BYTES);
        glEnableVertexArrayAttrib(grid, 1);
        glVertexArrayAttribIFormat(grid, 1, 2, GL_INT, 0);
        glVertexArrayAttribBinding(grid, 1, 0);
        glVertexArrayBindingDivisor(grid, 0, 1);
        initWash(gpu);
    }

    private void initWash(GpuScope gpu) {
        short[] order = new short[COAST_SIDE * COAST_SIDE * 6];
        int     n     = 0;
        for (int x = 0; x < COAST_SIDE; x++) {
            for (int z = 0; z < COAST_SIDE; z++) {
                // cut along the same diagonal as the ground
                int a = x * (COAST_SIDE + 1) + z, b = a + 1, c = a + COAST_SIDE + 1, d = c + 1;
                for (int corner : new int[] {a, b, c, b, d, c}) order[n++] = (short) corner;
            }
        }
        int coastCorners = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        coastInstances   = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        coastGrid        = gpu.own(glCreateVertexArrays(), id -> glDeleteVertexArrays(id));
        glNamedBufferData(coastCorners, order, GL_STATIC_DRAW);
        glVertexArrayElementBuffer(coastGrid, coastCorners);
        glVertexArrayVertexBuffer(coastGrid, 0, coastInstances, 0, 3 * Integer.BYTES);
        glEnableVertexArrayAttrib(coastGrid, 1);
        glVertexArrayAttribIFormat(coastGrid, 1, 3, GL_INT, 0);
        glVertexArrayAttribBinding(coastGrid, 1, 0);
        glVertexArrayBindingDivisor(coastGrid, 0, 1);
    }

    @Override
    public void prepare(RenderFrame frame) { waves.advance(frame.view().air(), frame.seconds()); }

    @Override
    public void draw(RenderFrame frame) {
        glBindTextureUnit(DEPTH_UNIT, frame.depthTexture());
        if (frame.view().cameraPos().y() > 0) drawSurface(frame);
        else {
            below.startShader();
            quad.draw();
            below.stopShader();
        }
        glBindTextureUnit(DEPTH_UNIT, 0);
    }

    private void drawSurface(RenderFrame frame) {
        Vec3f eye    = frame.view().cameraPos();
        float height = Math.max(eye.y(), LOWEST);
        int   out    = patches(height), count = 0;
        for (int row = 0; row < out; row++) {
            for (int sector = 0; sector < SECTORS; sector++) {
                if (!inSight(frame, sector, row, out, height, eye.y())) continue;
                seen[2 * count]     = sector;
                seen[2 * count + 1] = row;
                count++;
            }
        }
        if (count == 0) return;

        // a new one, as the last may still be drawn from
        glNamedBufferData(instances, (long) seen.length * Integer.BYTES, GL_STREAM_DRAW);
        glNamedBufferSubData(instances, 0, seen);

        glEnable(GL_DEPTH_TEST);
        glDepthMask(true);
        ground.bind();
        waves.bind();
        drawWash(height, out * PATCH);
        surface.startShader();
        surface.loadGrid(height, out * PATCH, waves.seconds(), waves.turns());
        glBindVertexArray(grid);
        glDrawElementsInstanced(GL_TRIANGLES, PATCH * PATCH * 6, GL_UNSIGNED_SHORT, 0, count);
        glBindVertexArray(0);
        surface.stopShader();
        waves.unbind();
        ground.unbind();
        glDepthMask(false);
        glDisable(GL_DEPTH_TEST);
    }

    /** Before the sea, which it hides where it lies higher. */
    private void drawWash(float height, int rows) {
        int count = ground.coastSquares(coast);
        if (count == 0) return;
        glNamedBufferData(coastInstances, (long) coast.length * Integer.BYTES, GL_STREAM_DRAW);
        glNamedBufferSubData(coastInstances, 0, coast);
        wash.startShader();
        wash.loadGrid(height, rows, waves.seconds(), waves.turns());
        glBindVertexArray(coastGrid);
        glDrawElementsInstanced(GL_TRIANGLES, COAST_SIDE * COAST_SIDE * 6, GL_UNSIGNED_SHORT, 0, count);
        glBindVertexArray(0);
        wash.stopShader();
    }

    /** How many patches there are from the camera to the last row. */
    private static int patches(float height) {
        double far = REACH / height;
        return (int) Math.ceil(Math.log(far + Math.sqrt(far * far + 1)) / (SeaShader.STEP * PATCH));
    }

    private static boolean inSight(RenderFrame frame, int sector, int row, int out, float height, float up) {
        double wide = SeaShader.STEP * PATCH;
        double from = height * Math.sinh(row * wide) - WAVES;
        double to   = (row + 1 == out ? SeaShader.HORIZON : height * Math.sinh((row + 1) * wide) + WAVES) / Math.cos(wide / 2);
        from = Math.max(from, 0);
        double x0 = Double.MAX_VALUE, x1 = -x0, z0 = x0, z1 = -x0;
        for (int corner = 0; corner < 4; corner++) {
            double angle = (sector + (corner & 1)) * wide, far = corner < 2 ? from : to;
            double x = far * Math.cos(angle), z = far * Math.sin(angle);
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            z0 = Math.min(z0, z);
            z1 = Math.max(z1, z);
        }
        return frame.sight().box((float) x0 - WAVES, -up - WAVES, (float) z0 - WAVES, (float) x1 + WAVES, -up + WAVES, (float) z1 + WAVES);
    }
}
