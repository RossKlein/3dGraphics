package Ross.Instance.features.sea;

import Ross.Modules.render.FullscreenQuad;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.SeaShader;

import static org.lwjgl.opengl.GL33.*;

/**
 * A flat sea at height 0. It has no geometry: one fullscreen quad whose shader meets each pixel's view ray with the
 * water plane and compares that with the depth of the solid world. So it reaches the horizon, and is right from below.
 */
public final class SeaRenderer implements RenderFeature {

    private SeaShader      shader;
    private FullscreenQuad quad;

    @Override public RenderStage stage() { return RenderStage.TRANSPARENT; }

    @Override
    public void init(GpuScope gpu) {
        shader = gpu.own(new SeaShader(), SeaShader::exit);
        quad   = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
    }

    @Override
    public void draw(RenderFrame frame) {
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, frame.depthTexture());
        shader.startShader();
        quad.draw();
        shader.stopShader();
        glBindTexture(GL_TEXTURE_2D, 0);
    }
}
