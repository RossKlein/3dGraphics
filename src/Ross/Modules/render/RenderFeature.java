package Ross.Modules.render;

/**
 * The GL half of something that can be drawn. Every method except {@link #stage} runs on the GL thread.
 *
 * <p>There is no dispose method: whatever {@link #init} or a later upload creates goes into the {@link GpuScope},
 * which frees it when its world is unloaded.
 */
public interface RenderFeature {

    RenderStage stage();

    /**
     * Creates shaders, buffers and textures. Called once, before anything is uploaded or drawn. Keep the scope if
     * later uploads create GL objects too.
     */
    void init(GpuScope gpu);

    /**
     * Issues the draw calls. The target is bound and the state of {@link #stage} is set. Called only once everything
     * the feature asked to load has arrived.
     */
    void draw(RenderFrame frame);
}
