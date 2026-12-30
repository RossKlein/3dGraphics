package Ross.Modules.render;

/**
 * One full-screen step of the {@link PostProcessChain}, such as god rays. Which passes run, and in what order, is part
 * of a world's recipe.
 *
 * All methods run on the GL thread.
 */
public interface PostProcessPass {

    /** Creates GL objects, which {@code gpu} frees. Called once, before the first {@link #run}. */
    void init(GpuScope gpu);

    /**
     * Reads {@code inputTexture} and draws one full-screen quad into {@code output}.
     *
     * @param inputTexture GL texture of the previous pass's result, or of the world buffer
     * @param output       bound, with the viewport set to its size. A pass that binds another target must restore both.
     *                     Its size can change from one frame to the next.
     */
    void run(int inputTexture, RenderTarget output);
}
