package Ross.Instance.features.terrain;

import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.Surroundings;
import Ross.Modules.shaders.SurroundingsShader;
import Ross.Modules.world.World;

import static org.lwjgl.opengl.GL46.*;

/**
 * Draws nothing itself, but tells the light what is around: where leaves close overhead and what colour the ground has, both by the kind
 * of ground. Comes after the terrain, whose ground of this frame it reads.
 */
public final class SurroundingsRenderer implements RenderFeature {

    // Fixed by a layout qualifier in the GLSL.
    private static final int UNIT = 24;

    private static final int SIDE = World.RING_VERTS, RING = SurroundingsShader.RING;

    private final DrawnGround ground;
    private SurroundingsShader shader;
    private int                map;

    public SurroundingsRenderer(DrawnGround ground) { this.ground = ground; }

    @Override public RenderStage stage() { return RenderStage.BACKGROUND; }

    @Override
    public void init(GpuScope gpu) {
        shader = gpu.own(new SurroundingsShader(), SurroundingsShader::exit);
        map    = gpu.own(glCreateTextures(GL_TEXTURE_2D), id -> glDeleteTextures(id));
        glTextureStorage2D(map, 1, GL_RGBA16F, SIDE, SIDE);
        glTextureParameteri(map, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTextureParameteri(map, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameteri(map, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTextureParameteri(map, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    @Override
    public void prepare(RenderFrame frame) {
        ground.bind();
        shader.startShader();
        glBindImageTexture(0, map, 0, false, 0, GL_WRITE_ONLY, GL_RGBA16F);
        glDispatchCompute(SIDE / SurroundingsShader.GROUP, SIDE / SurroundingsShader.GROUP, 1);
        glMemoryBarrier(GL_TEXTURE_FETCH_BARRIER_BIT);
        shader.stopShader();
        ground.unbind();
        glBindTextureUnit(UNIT, map);
    }

    @Override
    public Surroundings surroundings() {
        // Texels have their points in their middles, of which there is an even number.
        float step = World.LOD_STEP[RING];
        return new Surroundings(ground.middleX(RING) - 0.5f * step, ground.middleZ(RING) - 0.5f * step, SIDE * step);
    }

    @Override public void draw(RenderFrame frame) { }
}
