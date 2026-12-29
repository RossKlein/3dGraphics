package Ross.Instance.features.mist;

import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.FullscreenQuad;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.ShaftShader;

import static org.lwjgl.opengl.GL46.*;

/**
 * Shafts of light where the sun comes through between trees: the air is lit by the shadow map, a little everywhere and more in the mist of the
 * {@link MistRenderer}, which has to have drawn before. They are soft, so they are gathered for a quarter of the pixels, and
 * the few steps that each takes are blended with those of the pixels around it.
 */
public final class ShaftRenderer implements RenderFeature {

    // Fixed by layout qualifiers in the GLSL.
    private static final int DEPTH_UNIT = 5, MIST_UNIT = 16, SHAFTS_UNIT = 17;

    private final DrawnGround  ground;
    private final MistRenderer mist;
    private ShaftShader    gather, even, lay;
    private FullscreenQuad quad;
    /** As they are gathered and without the grain, half as wide and high as the picture; 0 until needed. */
    private final int[]    shafts = new int[2];
    private int            width, height;

    public ShaftRenderer(DrawnGround ground, MistRenderer mist) {
        this.ground = ground;
        this.mist   = mist;
    }

    @Override public RenderStage stage() { return RenderStage.TRANSPARENT; }

    @Override
    public void init(GpuScope gpu) {
        gather = gpu.own(ShaftShader.gather(), ShaftShader::exit);
        even   = gpu.own(ShaftShader.even(), ShaftShader::exit);
        lay    = gpu.own(ShaftShader.lay(), ShaftShader::exit);
        quad   = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
        gpu.own(this, renderer -> glDeleteTextures(renderer.shafts));
    }

    @Override
    public void draw(RenderFrame frame) {
        if (!frame.shafts()) return;
        fit((frame.width() + 1) / 2, (frame.height() + 1) / 2);
        glBindTextureUnit(DEPTH_UNIT, frame.depthTexture());
        glBindTextureUnit(MIST_UNIT, mist.map());
        ground.bind();
        gather.startShader();
        fill(shafts[0]);
        ground.unbind();
        glBindTextureUnit(SHAFTS_UNIT, shafts[0]);
        even.startShader();
        fill(shafts[1]);

        glBindTextureUnit(SHAFTS_UNIT, shafts[1]);
        lay.startShader();
        quad.draw();
        lay.stopShader();
        for (int unit : new int[] {DEPTH_UNIT, MIST_UNIT, SHAFTS_UNIT}) glBindTextureUnit(unit, 0);
    }

    private void fill(int texture) {
        glBindImageTexture(0, texture, 0, false, 0, GL_WRITE_ONLY, GL_RG16F);
        glDispatchCompute(groups(width), groups(height), 1);
        glMemoryBarrier(GL_TEXTURE_FETCH_BARRIER_BIT);
    }

    private void fit(int width, int height) {
        if (this.width == width && this.height == height) return;
        this.width  = width;
        this.height = height;
        glDeleteTextures(shafts);
        for (int i = 0; i < shafts.length; i++) {
            shafts[i] = glCreateTextures(GL_TEXTURE_2D);
            glTextureStorage2D(shafts[i], 1, GL_RG16F, width, height);
            glTextureParameteri(shafts[i], GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTextureParameteri(shafts[i], GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        }
    }

    private static int groups(int number) { return (number + ShaftShader.GROUP - 1) / ShaftShader.GROUP; }
}