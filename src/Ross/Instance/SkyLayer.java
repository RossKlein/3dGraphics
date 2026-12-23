package Ross.Instance;

import Ross.Modules.Job;
import Ross.Modules.JobModule;
import Ross.Modules.scene.BaseLayer;
import Ross.Modules.scene.FullscreenQuad;
import Ross.Modules.scene.GodRaysPass;
import Ross.Modules.scene.LayerManager;
import Ross.Modules.scene.RenderTarget;
import Ross.Modules.shaders.SkyShader;
import Ross.Modules.view.FrameSnapshot;

import java.util.Collections;
import java.util.List;

import static org.lwjgl.opengl.GL33.*;

/**
 * Renders a procedural sky as the first (background) WORLD layer.
 *
 * Pipeline:
 *   1. Draws a fullscreen quad at max depth with depth writes OFF, so all
 *      subsequent geometry in the same WORLD group naturally composites over it.
 *   2. Reconstructs per-pixel view ray directions from NDC via inverse
 *      projection/view, producing a view-direction-correct sky gradient.
 *   3. Adds a sun disc + halo where {@link FrameSnapshot} puts the sun.
 *
 * On the first {@link #render} call, lazily initialises GL resources AND
 * registers a {@link GodRaysPass} into the supplied {@link LayerManager}.
 */
public class SkyLayer extends BaseLayer {

    private final LayerManager layerManager;

    private SkyShader      shader;
    private FullscreenQuad quad;
    private boolean        glReady = false;

    public SkyLayer(LayerManager layerManager) {
        this.layerManager = layerManager;
    }

    // ---- Layer identity ----------------------------------------------------

    @Override public Group  getGroup() { return Group.WORLD; }
    @Override public int    getOrder() { return 0; }
    @Override public String getName()  { return "sky"; }

    // ---- Lifecycle ---------------------------------------------------------

    @Override public List<Job> onPush(JobModule jobs) { return Collections.emptyList(); }

    @Override
    public List<Job> onPop(JobModule jobs) {
        if (glReady) {
            shader.exit();
            quad.dispose();
        }
        return Collections.emptyList();
    }

    // ---- Render (GL thread) ------------------------------------------------

    @Override
    public List<Job> render(JobModule jobs, FrameSnapshot frame, RenderTarget target, double deltaTime) {
        if (!glReady) initGL();

        glDisable(GL_DEPTH_TEST);
        glDepthMask(false);

        shader.startShader();

        quad.draw();

        shader.stopShader();
        glDepthMask(true);
        glEnable(GL_DEPTH_TEST);

        return Collections.emptyList();
    }

    // ---- Lazy GL init (called once on the GL thread) -----------------------

    private void initGL() {
        shader = new SkyShader();
        quad   = new FullscreenQuad();

        layerManager.getPostProcessChain().addPass(new GodRaysPass());

        glReady = true;
    }
}
