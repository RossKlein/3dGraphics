package Ross.Instance.features.mist;

import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.FullscreenQuad;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.MistShader;
import Ross.Modules.world.World;
import Ross.Modules.world.terrain.surface.GroundType;

import static org.lwjgl.opengl.GL46.*;

/**
 * Mist that lies on the ground of forests and swamps and shows how far off things in them are, long before the haze of the whole
 * world begins. How much there is follows from the kind of ground, see {@link GroundType#misty}, which the shader reads from the
 * {@link DrawnGround}: nothing is stored or streamed.
 */
public final class MistRenderer implements RenderFeature {

    // Fixed by layout qualifiers in the GLSL.
    private static final int DEPTH_UNIT = 5, MIST_UNIT = 16;

    private static final int SIDE = World.RING_VERTS;

    private final DrawnGround ground;
    private MistShader     map, lay;
    private FullscreenQuad quad;
    private int            mist;

    public MistRenderer(DrawnGround ground) { this.ground = ground; }

    @Override public RenderStage stage() { return RenderStage.TRANSPARENT; }

    /** The texture that says how much lies where, see {@code mist/at.glsl}. It is there from {@link #init} on and of this frame once this has drawn. */
    int map() { return mist; }

    @Override
    public void init(GpuScope gpu) {
        map  = gpu.own(MistShader.map(), MistShader::exit);
        lay  = gpu.own(MistShader.lay(), MistShader::exit);
        quad = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
        mist = gpu.own(glCreateTextures(GL_TEXTURE_2D), id -> glDeleteTextures(id));
        glTextureStorage2D(mist, 1, GL_RG32F, SIDE, SIDE);
        glTextureParameteri(mist, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTextureParameteri(mist, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameteri(mist, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTextureParameteri(mist, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    @Override
    public void draw(RenderFrame frame) {
        ground.bind();
        map.startShader();
        glBindImageTexture(0, mist, 0, false, 0, GL_WRITE_ONLY, GL_RG32F);
        glDispatchCompute(SIDE / MistShader.GROUP, SIDE / MistShader.GROUP, 1);
        glMemoryBarrier(GL_TEXTURE_FETCH_BARRIER_BIT);

        glBindTextureUnit(DEPTH_UNIT, frame.depthTexture());
        glBindTextureUnit(MIST_UNIT, mist);
        lay.startShader();
        lay.loadSunward(!frame.shafts());
        quad.draw();
        lay.stopShader();
        glBindTextureUnit(DEPTH_UNIT, 0);
        glBindTextureUnit(MIST_UNIT, 0);
        ground.unbind();
    }
}
