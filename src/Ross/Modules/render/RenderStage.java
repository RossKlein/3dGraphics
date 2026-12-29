package Ross.Modules.render;

import java.util.Locale;

import static org.lwjgl.opengl.GL33.*;

/**
 * When a {@link RenderFeature} draws. Stages run in the order listed here, and each sets the depth and blend state its
 * features rely on, so a feature neither sets that state nor restores it.
 */
public enum RenderStage {

    /** Behind everything: no depth test, and leaves the depth buffer alone. */
    BACKGROUND(false, false, Blend.NONE),

    /** Solid geometry, in any order. */
    OPAQUE(true, true, Blend.NONE),

    /**
     * Solid geometry that looks up the sun's shadows while it is drawn, instead of leaving that to the {@link LightPass}. The shadows are drawn
     * between {@link #OPAQUE} and this, only where they are needed, so a feature has to say where that is, see {@link RenderFeature#place}.
     */
    SHADED(true, true, Blend.NONE),

    /**
     * What is seen through, such as water. No depth test or write: a feature compares with the depth of the solid world
     * itself, from {@link RenderFrame#depthTexture}, because it needs to know how far behind that is. One whose own parts hide each
     * other, such as waves, may turn both on for itself.
     *
     * <p>A fragment shader writes two colours: {@code layout(location = 0, index = 0)} is the light added, and
     * {@code layout(location = 0, index = 1)} is how much of what is behind still shows, per channel. One alpha could
     * not do that, and water swallows red long before blue. To leave the target's alpha alone, the first has alpha 0
     * and the second alpha 1. Water does not: it says there how fast it moves, see {@code common/speed.glsl}.
     */
    TRANSPARENT(false, false, Blend.ADD_AND_FILTER),

    /** Drawn straight to the screen after the post-processing passes. */
    UI(false, false, Blend.ALPHA);

    /** How a fragment is combined with what the target already holds. */
    private enum Blend {
        NONE(GL_ONE, GL_ZERO),
        ALPHA(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA),
        /** {@code first output + target * second output}. */
        ADD_AND_FILTER(GL_ONE, GL_SRC1_COLOR);

        private final int source;
        private final int destination;

        Blend(int source, int destination) {
            this.source      = source;
            this.destination = destination;
        }

        private void apply() {
            if (this == NONE) {
                glDisable(GL_BLEND);
                return;
            }
            glEnable(GL_BLEND);
            glBlendFunc(source, destination);
        }
    }

    private final String  label = name().toLowerCase(Locale.ROOT);
    private final boolean depthTest;
    private final boolean depthWrite;
    private final Blend   blend;

    RenderStage(boolean depthTest, boolean depthWrite, Blend blend) {
        this.depthTest  = depthTest;
        this.depthWrite = depthWrite;
        this.blend      = blend;
    }

    /** What the stage is called in a profile. */
    String label() { return label; }

    /** Sets this stage's state. GL thread only. */
    void begin() {
        if (depthTest) glEnable(GL_DEPTH_TEST); else glDisable(GL_DEPTH_TEST);
        glDepthMask(depthWrite);
        blend.apply();
    }
}
