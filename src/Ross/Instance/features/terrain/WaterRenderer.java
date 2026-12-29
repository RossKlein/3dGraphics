package Ross.Instance.features.terrain;

import Ross.Modules.render.GpuScope;
import Ross.Modules.render.Mirror;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.CurrentShader;
import Ross.Modules.shaders.WaterShader;
import Ross.Modules.world.World;

import java.util.List;

import static org.lwjgl.opengl.GL46.*;

/**
 * The water of streams and ponds: the same grid as the ground's, as much higher as the water stands, in only those
 * squares of it that have any. It is as fine as the ground, so the two meet at the same place in every ring.
 *
 * <p>A picture of running water, painted once, is laid over it along the current and carried on by it. It mirrors the clouds and,
 * from a copy of the picture so far, the land and the trees around, see {@code common/mirrored.glsl}; those that are not in it come from
 * the panorama, see {@code common/panorama.glsl}.
 */
final class WaterRenderer implements RenderFeature {

    // Fixed by layout qualifiers in the GLSL.
    private static final int DEPTH_UNIT = 5, WATER_UNIT = 8, CURRENT_UNIT = 15, LIT_UNIT = 19;

    /** Texels along a side of the picture of running water, and of the groups that paint it. */
    private static final int PICTURE = 1024, GROUP = 8;

    private static final int SIDE = TerrainRing.WATER_SQUARE, VERTS = SIDE + 1;

    private final TerrainRenderer terrain;
    private final WaterPatches    patches;
    private final int[] squares = new int[3 * World.LOD_COUNT * (TerrainRing.WATER_SQUARES + 1) * (TerrainRing.WATER_SQUARES + 1)];

    private WaterShader shader;
    private int         vao, corners, instances, current;
    private double      seconds;

    WaterRenderer(TerrainRenderer terrain) {
        this.terrain = terrain;
        patches      = new WaterPatches(terrain.store());
    }

    @Override public RenderStage stage() { return RenderStage.TRANSPARENT; }

    @Override
    public void init(GpuScope gpu) {
        shader    = gpu.own(new WaterShader(), WaterShader::exit);
        current   = picture(gpu);
        vao       = gpu.own(glGenVertexArrays(), id -> glDeleteVertexArrays(id));
        corners   = gpu.own(glGenBuffers(), id -> glDeleteBuffers(id));
        instances = gpu.own(glGenBuffers(), id -> glDeleteBuffers(id));

        short[] order = new short[SIDE * SIDE * 6];
        int     n     = 0;
        for (int x = 0; x < SIDE; x++) {
            for (int z = 0; z < SIDE; z++) {
                // cut along the same diagonal as the ground
                int a = x * VERTS + z, b = a + 1, c = a + VERTS, d = c + 1;
                for (int corner : new int[] {a, b, c, b, d, c}) order[n++] = (short) corner;
            }
        }
        glBindVertexArray(vao);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, corners);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, order, GL_STATIC_DRAW);
        glBindBuffer(GL_ARRAY_BUFFER, instances);
        glBufferData(GL_ARRAY_BUFFER, (long) squares.length * Integer.BYTES, GL_STREAM_DRAW);
        glEnableVertexAttribArray(0);
        glVertexAttribIPointer(0, 3, GL_INT, 0, 0);
        glVertexAttribDivisor(0, 1);
        glBindVertexArray(0);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
    }

    private static int picture(GpuScope gpu) {
        int id = gpu.own(glCreateTextures(GL_TEXTURE_2D), it -> glDeleteTextures(it));
        glTextureStorage2D(id, Integer.numberOfTrailingZeros(PICTURE) + 1, GL_RGBA16F, PICTURE, PICTURE);
        glTextureParameteri(id, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTextureParameteri(id, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameterf(id, GL_TEXTURE_MAX_ANISOTROPY, 4);
        CurrentShader painter = new CurrentShader();
        painter.startShader();
        glBindImageTexture(0, id, 0, false, 0, GL_WRITE_ONLY, GL_RGBA16F);
        glDispatchCompute(PICTURE / GROUP, PICTURE / GROUP, 1);
        glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT | GL_FRAMEBUFFER_BARRIER_BIT);
        painter.exit();
        glGenerateTextureMipmap(id);
        return id;
    }

    @Override public void prepare(RenderFrame frame) { patches.update(frame.view().cameraPos()); }

    @Override public List<Mirror> mirrors() { return patches.found(); }

    @Override
    public void draw(RenderFrame frame) {
        seconds = (seconds + frame.seconds()) % WaterShader.AGAIN;
        int count = 0;
        for (TerrainRing ring : terrain.rings()) count = ring.waterSquares(squares, count);
        if (count == 0) return;

        glBindBuffer(GL_ARRAY_BUFFER, instances);
        // a new one, as the last may still be drawn from
        glBufferData(GL_ARRAY_BUFFER, (long) squares.length * Integer.BYTES, GL_STREAM_DRAW);
        glBufferSubData(GL_ARRAY_BUFFER, 0, squares);
        glBindBuffer(GL_ARRAY_BUFFER, 0);

        terrain.bind();
        glBindTextureUnit(DEPTH_UNIT, frame.depthTexture());
        glBindTextureUnit(WATER_UNIT, terrain.waterTexture());
        glBindTextureUnit(CURRENT_UNIT, current);
        glBindTextureUnit(LIT_UNIT, frame.litNow().getAsInt());
        shader.startShader();
        shader.loadSeconds((float) seconds);
        // the sea, drawn before, hides it where it stands higher
        glEnable(GL_DEPTH_TEST);
        glDepthMask(false);
        glBindVertexArray(vao);
        glDrawElementsInstanced(GL_TRIANGLES, SIDE * SIDE * 6, GL_UNSIGNED_SHORT, 0, count / 3);
        glBindVertexArray(0);
        glDisable(GL_DEPTH_TEST);
        shader.stopShader();
        glBindTextureUnit(DEPTH_UNIT, 0);
        glBindTextureUnit(WATER_UNIT, 0);
        glBindTextureUnit(CURRENT_UNIT, 0);
        glBindTextureUnit(LIT_UNIT, 0);
        terrain.unbind();
    }
}