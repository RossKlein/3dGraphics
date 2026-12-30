package Ross.Modules.render;

/**
 * Abstraction over a render destination — either an offscreen {@link Framebuffer}
 * or the {@link ScreenTarget} (default framebuffer 0).
 *
 * A {@link PostProcessPass} receives its output already bound, and can query its
 * dimensions.
 */
public interface RenderTarget {
    /** Bind this framebuffer as the current GL render target. */
    void bind();

    /** Unbind (restores default framebuffer 0). */
    void unbind();

    int getWidth();
    int getHeight();
}
