package Ross.Modules.scene;

import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;

import static org.lwjgl.opengl.GL33.*;

/** A plain dark sky, for when there is no world yet. */
final class Backdrop implements RenderFeature {

    private static final float[] COLOUR = { 0.07f, 0.11f, 0.17f, 1f };

    @Override public RenderStage stage() { return RenderStage.BACKGROUND; }

    @Override public void init(GpuScope gpu) { }

    @Override
    public void draw(RenderFrame frame) {
        // Clears only this buffer, leaving the engine's clear colour as it is.
        glClearBufferfv(GL_COLOR, 0, COLOUR);
    }
}
