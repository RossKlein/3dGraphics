package Ross.Instance.features.corals;

import Ross.Modules.coral.CoralKind;
import Ross.Modules.coral.CoralSize;
import Ross.Modules.coral.CoralSquare;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ScatterRenderer;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.scatter.Squares;
import Ross.Modules.shaders.CoralShader;
import org.lwjgl.system.MemoryUtil;

/** Draws every coral in sight, see {@link ScatterRenderer}. The shader meets them with the {@link DrawnGround}, so this draws after the terrain. */
final class CoralRenderer extends ScatterRenderer<CoralSquare> {

    /** A coarse surface is off by roughly this much of its cell. */
    private static final double ERROR_PER_CELL = 0.35;

    private final DrawnGround ground;
    private CoralShader shader, dissolving, partlyDepth, depth, dissolvingDepth;

    CoralRenderer(Squares squares, DrawnGround ground) {
        super("corals", squares, CoralSize.values(), CoralKind.ALL.size(), ERROR_PER_CELL, CoralShader.INSTANCE_BYTES,
                CoralRecipe.STRIDE, CoralRecipe.LAYOUT);
        this.ground = ground;
    }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    @Override
    public void init(GpuScope gpu) {
        super.init(gpu);
        shader          = gpu.own(CoralShader.lit(false), CoralShader::exit);
        dissolving      = gpu.own(CoralShader.lit(true), CoralShader::exit);
        partlyDepth     = gpu.own(CoralShader.dissolvingDepth(), CoralShader::exit);
        depth           = gpu.own(CoralShader.shadow(false), CoralShader::exit);
        dissolvingDepth = gpu.own(CoralShader.shadow(true), CoralShader::exit);
    }

    void upload(CoralKind kind, ScatterModel model) {
        if (model != null) upload(kind.id(), model, 0);
    }

    @Override
    protected void write(long to, CoralSquare square, int i, int[] kept, float x, float y, float z, int share) {
        int[] look = square.look();
        int   at   = i * CoralSquare.LOOK;
        MemoryUtil.memPutFloat(to, x);
        MemoryUtil.memPutFloat(to + 4, y);
        MemoryUtil.memPutFloat(to + 8, z);
        MemoryUtil.memPutFloat(to + 12, square.place()[i * CoralSquare.PLACE + 3]);
        MemoryUtil.memPutInt(to + 16, look[at]);
        MemoryUtil.memPutInt(to + 20, look[at + 1]);
        MemoryUtil.memPutInt(to + 24, look[at + 2]);
        MemoryUtil.memPutInt(to + 28, look[at + 3]);
        MemoryUtil.memPutInt(to + 32, share);
    }

    @Override protected int most() { return 600_000; }

    @Override protected void bind()   { ground.bind(); }
    @Override protected void unbind() { ground.unbind(); }

    @Override
    protected void draw(MeshPool pool, Pass pass, long offset, int commands) {
        CoralShader program = switch (pass) {
            case WHOLE         -> shader;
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
