package Ross.Instance.features.sky;

import Ross.Modules.render.FullscreenQuad;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.SkyShader;

/**
 * A procedural sky behind everything else: one fullscreen quad whose shader
 * reconstructs the view ray of each pixel, draws the sky gradient and adds a sun
 * disc and halo where the frame puts the sun.
 */
public final class SkyRenderer implements RenderFeature {

    private SkyShader      shader;
    private FullscreenQuad quad;

    @Override public RenderStage stage() { return RenderStage.BACKGROUND; }

    @Override
    public void init(GpuScope gpu) {
        shader = gpu.own(new SkyShader(), SkyShader::exit);
        quad   = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
    }

    @Override
    public void draw(RenderFrame frame) {
        shader.startShader();
        quad.draw();
        shader.stopShader();
    }
}
