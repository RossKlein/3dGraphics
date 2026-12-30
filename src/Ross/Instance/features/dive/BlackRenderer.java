package Ross.Instance.features.dive;

import Ross.Modules.render.FullscreenQuad;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.BlackShader;

import java.util.function.DoubleSupplier;

/** Lays black over the finished picture, below the UI. */
public final class BlackRenderer implements RenderFeature {

    private final DoubleSupplier black;
    private BlackShader    shader;
    private FullscreenQuad quad;

    /** @param black how much of it, 0 to 1. Asked by the render thread */
    public BlackRenderer(DoubleSupplier black) { this.black = black; }

    @Override public RenderStage stage() { return RenderStage.UI; }

    @Override
    public void init(GpuScope gpu) {
        shader = gpu.own(new BlackShader(), BlackShader::exit);
        quad   = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
    }

    @Override
    public void draw(RenderFrame frame) {
        double shows = black.getAsDouble();
        if (shows <= 0) return;
        shader.startShader();
        shader.load(shows);
        quad.draw();
        shader.stopShader();
    }
}