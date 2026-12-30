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
     * Brings up to date what {@link #draw} and {@link #renderShadow} both go by. Called once a frame before anything
     * else, under the same condition as {@code draw}, with the frame's {@code FrameData} uploaded.
     */
    default void prepare(RenderFrame frame) { }

    /** Where this feature keeps the sun from everything, or null if it does not. Good after {@link #prepare}. */
    default SunShade shade() { return null; }

    /**
     * Writes what {@link #renderShadow} is going to draw by instances. Called for each layer that is due, all of them
     * before anything is drawn, in the order of drawing.
     */
    default void listShadow(ShadowFrame shadow, FrameList list) { }

    /** Writes what {@link #draw} is going to draw by instances, after every {@link #listShadow}. */
    default void list(RenderFrame frame, FrameList list) { }

    /**
     * Draws the depth of what casts a shadow into one layer of the shadow map, which is bound with its state set.
     * Draws nothing unless overridden.
     */
    default void renderShadow(ShadowFrame shadow) { }

    /**
     * Issues the draw calls. The target is bound and the state of {@link #stage} is set. Called only once everything
     * the feature asked to load has arrived.
     */
    void draw(RenderFrame frame);
}
