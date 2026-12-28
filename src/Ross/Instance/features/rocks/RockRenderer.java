package Ross.Instance.features.rocks;

import Ross.Modules.render.BlockPool;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ScatterRenderer;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockCharacter;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scatter.Layer;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.scatter.Squares;
import Ross.Modules.shaders.RockShader;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.texture.Texture;
import Ross.Modules.world.terrain.placement.PlateLie;
import Ross.Modules.world.terrain.placement.RockPacking;
import Ross.Modules.world.terrain.placement.RockTile;
import org.lwjgl.system.MemoryUtil;

/**
 * Draws every rock in sight, see {@link ScatterRenderer}. What is a rock's own is here: its shaders and their record,
 * and how the plates lie, which goes to the GPU with their square.
 *
 * <p>The shader meets the rocks with the {@link DrawnGround}, so this draws after the terrain.
 */
public final class RockRenderer extends ScatterRenderer<RockTile> {

    /** A coarse surface is off by roughly this much of its cell. */
    private static final double ERROR_PER_CELL = 0.35;

    /** Metres; see {@link RockShader#loadCamera}. */
    private static final double ANCHOR_STEP = 4096;

    private static final int INITIAL_PLATES = 1 << 10;

    private final RockCatalog catalog;
    private final DrawnGround ground;

    /** Of each kind: metres across, below zero for a plate, which is how the shader tells it; and its beds, packed. */
    private final float[] metres;
    private final int[]   beds;

    private RockShader shader, dissolving, partlyDepth;
    private RockShader depth, dissolvingDepth;
    private BlockPool  lies;

    RockRenderer(RockCatalog catalog, Squares squares, DrawnGround ground) {
        super("rocks", squares, RockSize.values(), catalog.kinds().size(), ERROR_PER_CELL, RockShader.INSTANCE_BYTES,
                RockVertices.STRIDE, RockVertices.LAYOUT);
        this.catalog = catalog;
        this.ground  = ground;
        this.metres  = new float[catalog.kinds().size()];
        this.beds    = new int[metres.length];
        for (RockKind kind : catalog.kinds()) {
            metres[kind.id()] = (float) kind.size().metres * (isPlate(kind) ? -1 : 1);
            beds[kind.id()]   = packBed(kind.bed());
        }
    }

    private static boolean isPlate(RockKind kind) { return kind.form() == RockKind.Form.PLATE; }

    /** The upper half of a record's last word but one: x and z of the beds' normal, a signed byte each. */
    private static int packBed(float[] bed) {
        return (Math.round(bed[0] * 127) & 0xFF) << 16 | (Math.round(bed[2] * 127) & 0xFF) << 24;
    }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation and uploads (GL thread) ----------------------------

    @Override
    public void init(GpuScope gpu) {
        super.init(gpu);
        RockCharacter character = catalog.character();
        ground.use(character.stones());
        shader          = gpu.own(RockShader.instanced(), RockShader::exit);
        dissolving      = gpu.own(RockShader.dissolving(), RockShader::exit);
        partlyDepth     = gpu.own(RockShader.dissolvingDepth(), RockShader::exit);
        depth           = gpu.own(RockShader.shadow(), RockShader::exit);
        dissolvingDepth = gpu.own(RockShader.dissolvingShadow(), RockShader::exit);
        lies            = gpu.own(new BlockPool(PlateLie.WORDS, INITIAL_PLATES), BlockPool::dispose);
    }

    void upload(RockKind kind, ScatterModel rock) {
        if (rock != null) upload(kind.id(), rock, isPlate(kind) ? RockShader.BEND : 0);
    }

    void upload(int slot, StoneRecipe.Part part, Texture texture) {
        if (texture != null) ground.upload(slot, part, texture);
    }

    // ---- Squares ----------------------------------------------------------

    /** Brings the lies of its plates to the GPU, and gives the blocks they are in. */
    @Override
    protected int[] arrived(RockTile tile) {
        if (tile.lies().length == 0) return null;
        int[] blocks = new int[tile.lies().length / PlateLie.WORDS];
        for (int i = 0; i < blocks.length; i++) blocks[i] = lies.add(tile.lies(), i * PlateLie.WORDS);
        return blocks;
    }

    @Override
    protected void gone(int[] blocks) {
        for (int block : blocks) lies.free(block);
    }

    @Override
    protected float slack(RockTile tile, int i) { return RockPacking.dropped(tile.look()[i * RockTile.LOOK + 5]); }

    @Override protected int most() { return 600_000; }

    /** Plates are of the largest size only. */
    @Override
    protected float bend(Layer layer) { return layer == RockSize.COLOSSAL ? RockShader.BEND : 0; }

    // ---- Drawing ----------------------------------------------------------

    @Override
    protected void write(long to, RockTile tile, int i, int[] blocks, float x, float y, float z, int share) {
        int[]   look  = tile.look();
        int     at    = i * RockTile.LOOK;
        int     kind  = tile.kind()[i] & 0xFFFF;
        float   scale = tile.place()[i * RockTile.PLACE + 3];
        boolean plate = metres[kind] < 0;
        MemoryUtil.memPutFloat(to, x);
        MemoryUtil.memPutFloat(to + 4, y);
        MemoryUtil.memPutFloat(to + 8, z);
        MemoryUtil.memPutFloat(to + 12, scale);
        MemoryUtil.memPutInt(to + 16, look[at]);
        MemoryUtil.memPutInt(to + 20, look[at + 1]);
        MemoryUtil.memPutInt(to + 24, look[at + 4]);
        MemoryUtil.memPutInt(to + 28, share);
        MemoryUtil.memPutFloat(to + 32, metres[kind] * scale);
        MemoryUtil.memPutInt(to + 36, look[at + 5] & 0xFFFF | beds[kind]);
        MemoryUtil.memPutInt(to + 40, plate ? blocks[look[at + 2]]
                : Float.floatToRawIntBits(RockPacking.dropped(look[at + 5])));
    }

    @Override
    protected void bind() {
        ground.bind();
        lies.bind(RockShader.LIES);
    }

    @Override protected void unbind() { ground.unbind(); }

    @Override
    protected void draw(MeshPool pool, Pass pass, long offset, int commands) {
        RockShader program = switch (pass) {
            case WHOLE         -> shader;
            case PARTLY        -> dissolving;
            case PARTLY_DEPTH  -> partlyDepth;
            case WHOLE_DEPTH   -> depth;
            case PARTLY_SHADOW -> dissolvingDepth;
        };
        int anchorX = (int) (Math.floor(cameraX() / ANCHOR_STEP) * ANCHOR_STEP);
        int anchorZ = (int) (Math.floor(cameraZ() / ANCHOR_STEP) * ANCHOR_STEP);
        program.startShader();
        program.loadCamera(anchorX, anchorZ,
                (float) (cameraX() - anchorX), (float) cameraY(), (float) (cameraZ() - anchorZ));
        pool.drawIndirect(offset, commands);
        program.stopShader();
    }
}
