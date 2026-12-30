package Ross.Modules.render;

import java.util.List;

/**
 * The GL half of something that can be drawn. Every method except {@link #stage} and {@link #find} runs on the GL thread.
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

    /**
     * Looks up what is near, for the {@link Listing}s of this frame. On any thread, at the same time as the {@link #prepare} of all features,
     * so neither may go by the other.
     */
    default void find(RenderFrame frame) { }

    /** Whether {@link #find} does anything. */
    default boolean finds() { return false; }

    /** Sends to the graphics card what {@link #find} has found to be new. */
    default void sendFound() { }

    /**
     * Metres from the camera to the ground nearest to it, roughly, or 0 for a feature that does not know. Good after
     * {@link #prepare}.
     */
    default float groundAway() { return 0; }

    /** The patches of water near the camera where this feature mirrors what stands around. Good after {@link #prepare}. */
    default List<Mirror> mirrors() { return List.of(); }

    /** How many times larger than it is this feature draws the sky, from the middle of the picture on, so that the smoothing finds it again. */
    default float skyZoom() { return 1; }

    /** Where this feature keeps the sun from everything, or null if it does not. Good after {@link #prepare}. */
    default SunShade shade() { return null; }

    /** Where the map lies that this feature has made of what is around, or null if it does not. Good after {@link #prepare}. */
    default Surroundings surroundings() { return null; }

    /**
     * What works out what {@link #renderShadow} is going to draw by instances, or null if it draws nothing so. Asked for each layer that is
     * due, before anything is drawn. All that is asked for in a frame may then be worked out at once, by several threads.
     */
    default Listing shadowListing(ShadowFrame shadow) { return null; }

    /** The same for {@link #renderPanorama}, if a side of it is due. */
    default Listing panoramaListing(PanoramaFrame panorama) { return null; }

    /** The same for {@link #draw}. */
    default Listing listing(RenderFrame frame) { return null; }

    /**
     * Draws the depth of what casts a shadow into one layer of the shadow map, which is bound with its state set.
     * Draws nothing unless overridden.
     */
    default void renderShadow(ShadowFrame shadow) { }

    /**
     * Draws what water is to mirror even where it is not on the screen into one side of the {@link Panorama}, which is bound with its state
     * set, by shaders that write as {@code panorama/write.glsl} does. Draws nothing unless overridden.
     */
    default void renderPanorama(PanoramaFrame panorama) { }

    /**
     * Issues the draw calls. The target is bound and the state of {@link #stage} is set. Called only once everything
     * the feature asked to load has arrived.
     */
    void draw(RenderFrame frame);

    /**
     * For {@link RenderStage#SHADED}: works out what {@link #draw} is going to draw, and marks where it will look up the sun's shadows, by
     * {@code needShadow} in {@code shadow/marks.glsl}. Called once everything {@code OPAQUE} is drawn and before the shadows are.
     */
    default void place(RenderFrame frame) { }

    /** Whether it looks up shadows where it has not marked that it does, so that all of them have to be drawn. */
    default boolean needsAllShadows() { return false; }

    /** Whether {@link #drawLast} is to be called. */
    default boolean drawsLast() { return false; }

    /**
     * Issues further draw calls once every feature of the same stage has drawn, with the same state set: for what costs
     * a lot to colour and is much covered by others.
     */
    default void drawLast(RenderFrame frame) { }
}
