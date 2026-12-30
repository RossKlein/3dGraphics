package Ross.Modules.render;

import Ross.Modules.shaders.GodRaysShader;

import static org.lwjgl.opengl.GL33.*;

/**
 * Adds the shafts of light that come from the sun past what stands before it ("god rays"), by gathering light on the way
 * from each pixel to the sun (GPU Gems 3, chapter 13). They are soft, so all but the adding is done on half the
 * picture's pixels across and up.
 *
 * <p>The shaders read the sun from the {@code FrameData} uniform block, which is still bound when the passes run.
 */
public class GodRaysPass implements PostProcessPass {

    private GodRaysShader  light, rays, add;
    private FullscreenQuad quad;
    /** Half the size of the picture; null until needed. */
    private Framebuffer    lit, gathered;

    @Override
    public void init(GpuScope gpu) {
        light = gpu.own(new GodRaysShader(GodRaysShader.Step.LIGHT), GodRaysShader::exit);
        rays  = gpu.own(new GodRaysShader(GodRaysShader.Step.RAYS), GodRaysShader::exit);
        add   = gpu.own(new GodRaysShader(GodRaysShader.Step.ADD), GodRaysShader::exit);
        quad  = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
        // The buffers are replaced when the picture changes size, so free whichever exist at the end.
        gpu.own(this, GodRaysPass::disposeBuffers);
    }

    @Override
    public void run(int inputTexture, RenderTarget output) {
        fit((output.getWidth() + 1) / 2, (output.getHeight() + 1) / 2);
        draw(light, lit, inputTexture);
        draw(rays, gathered, lit.getColorTexture());

        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, gathered.getColorTexture());
        draw(add, output, inputTexture);
    }

    private void draw(GodRaysShader shader, RenderTarget to, int texture) {
        to.bind();
        glViewport(0, 0, to.getWidth(), to.getHeight());
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        shader.startShader();
        quad.draw();
        shader.stopShader();
    }

    private void fit(int width, int height) {
        if (lit != null && lit.getWidth() == width && lit.getHeight() == height) return;
        disposeBuffers();
        lit      = new Framebuffer(width, height, GL_R16F);
        gathered = new Framebuffer(width, height, GL_RGBA16F);
    }

    private void disposeBuffers() {
        if (lit == null) return;
        lit.dispose();
        gathered.dispose();
        lit = gathered = null;
    }
}
