package Ross.Instance.features.accents;

import Ross.Modules.accent.Accent;
import Ross.Modules.accent.AccentMesh;
import Ross.Modules.accent.AccentSize;
import Ross.Modules.accent.AccentSquare;
import Ross.Modules.accent.Accents;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ScatterRenderer;
import Ross.Modules.scatter.Layer;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.scatter.Squares;
import Ross.Modules.shaders.AccentShader;
import org.lwjgl.system.MemoryUtil;

import java.util.List;

import static org.lwjgl.opengl.GL33.*;

/** Draws every bush, patch of moss and piece of dead wood in sight, see {@link ScatterRenderer}. */
final class AccentRenderer extends ScatterRenderer<AccentSquare> {

    /** A level's cell is already how far it is off; less than that, so that coarser ones take over sooner. */
    private static final double ERROR_PER_CELL = .75;

    private final AccentTextures textures = new AccentTextures();
    private AccentShader lit, dissolving, partlyDepth, depth, dissolvingDepth;

    AccentRenderer(Squares squares) {
        super("accents", squares, AccentSize.values(), Accents.ALL.size() * Accent.VARIANTS, ERROR_PER_CELL, AccentShader.INSTANCE_BYTES,
                AccentMesh.STRIDE, AccentGalleryRenderer.LAYOUT);
    }

    AccentTextures textures() { return textures; }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    @Override
    public void init(GpuScope gpu) {
        super.init(gpu);
        lit             = gpu.own(AccentShader.copies(false), AccentShader::exit);
        dissolving      = gpu.own(AccentShader.copies(true), AccentShader::exit);
        partlyDepth     = gpu.own(AccentShader.dissolvingDepth(), AccentShader::exit);
        depth           = gpu.own(AccentShader.copiesShadow(false), AccentShader::exit);
        dissolvingDepth = gpu.own(AccentShader.copiesShadow(true), AccentShader::exit);
        textures.init(gpu);
    }

    /** @param number of the kind in {@link Accents#ALL} */
    void upload(int number, List<ScatterModel> variants) {
        if (variants == null) return;
        for (int i = 0; i < variants.size(); i++) upload(number * Accent.VARIANTS + i, variants.get(i), 0);
    }

    /** Those of moss and ferns would hardly show. */
    @Override protected boolean casts(Layer layer) { return layer != AccentSize.SMALL; }

    @Override
    protected void write(long to, AccentSquare square, int i, int[] kept, float x, float y, float z, int share) {
        int at = i * AccentSquare.LOOK;
        MemoryUtil.memPutFloat(to, x);
        MemoryUtil.memPutFloat(to + 4, y);
        MemoryUtil.memPutFloat(to + 8, z);
        MemoryUtil.memPutFloat(to + 12, square.place()[i * AccentSquare.PLACE + 3]);
        MemoryUtil.memPutInt(to + 16, square.look()[at]);
        MemoryUtil.memPutInt(to + 20, square.look()[at + 1]);
        MemoryUtil.memPutInt(to + 24, square.look()[at + 2]);
        MemoryUtil.memPutInt(to + 28, share);
    }

    @Override protected int most() { return 300_000; }

    /** Leaves have no back. */
    @Override
    protected void bind() {
        textures.bind();
        glDisable(GL_CULL_FACE);
    }

    @Override protected void unbind() { glEnable(GL_CULL_FACE); }

    @Override
    protected void draw(MeshPool pool, Pass pass, long offset, int commands) {
        AccentShader program = switch (pass) {
            case WHOLE         -> lit;
            case PARTLY        -> dissolving;
            case PARTLY_DEPTH  -> partlyDepth;
            case WHOLE_DEPTH   -> depth;
            case PARTLY_SHADOW -> dissolvingDepth;
        };
        program.startShader();
        pool.drawIndirect(offset, commands);
        program.stopShader();
    }
}
