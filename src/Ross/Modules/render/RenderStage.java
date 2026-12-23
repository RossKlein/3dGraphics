package Ross.Modules.render;

import static org.lwjgl.opengl.GL33.*;

/**
 * When a {@link RenderFeature} draws. Stages run in the order listed here, and each sets the depth and blend state its
 * features rely on, so a feature neither sets that state nor restores it.
 */
public enum RenderStage {

    /** Behind everything: no depth test, and leaves the depth buffer alone. */
    BACKGROUND(false, false, false),

    /** Solid geometry, in any order. */
    OPAQUE(true, true, false),

    /** Drawn straight to the screen after the post-processing passes. */
    UI(false, false, true);

    private final boolean depthTest;
    private final boolean depthWrite;
    private final boolean blend;

    RenderStage(boolean depthTest, boolean depthWrite, boolean blend) {
        this.depthTest  = depthTest;
        this.depthWrite = depthWrite;
        this.blend      = blend;
    }

    /** Sets this stage's state. GL thread only. */
    void begin() {
        if (depthTest) glEnable(GL_DEPTH_TEST); else glDisable(GL_DEPTH_TEST);
        glDepthMask(depthWrite);
        if (blend) {
            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        } else {
            glDisable(GL_BLEND);
        }
    }
}
