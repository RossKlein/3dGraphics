package Ross.Instance.features.rocks;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ShadowFrame;
import Ross.Modules.render.Sight;
import Ross.Modules.render.TexturePool;
import Ross.Modules.rock.RockCharacter;
import Ross.Modules.rock.RockMesh;
import Ross.Modules.shaders.RockShader;
import Ross.Modules.shaders.StoneShader;
import Ross.Modules.stone.StoneMaker;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.texture.Texture;

import java.nio.ByteBuffer;
import java.util.List;

import static org.lwjgl.opengl.GL33.glBindVertexArray;

/** Draws the stone gallery: for every stone the same wall, boulder and two panes, on a floor. */
public final class StoneGalleryRenderer implements RenderFeature {

    static final int BOULDER = 0;
    static final int WALL    = 1;

    /** Metres from the middle of a wall towards the camera to what stands before it. */
    static final float FRONT = 11f;

    /** One level of detail of a rock, not yet on the GPU. */
    record Level(ByteBuffer vertices, ByteBuffer indices, double cell) { }

    /**
     * A generated rock, not yet on the GPU.
     *
     * @param levels finest first
     * @param min    corner of the box around the rock, from its origin
     * @param max    the opposite corner
     * @param bed    unit normal of its beds
     */
    record Mesh(List<Level> levels, float[] min, float[] max, float[] bed) { }

    /** A rock on the GPU, at the size it is shown. */
    private record Shown(MeshPool.Range[] levels, double[] cellSizes, float scale, float[] min, float[] max,
                         float[] beds) { }

    /** Metres across that the two rocks are shown. */
    private static final float[] WIDTH = { 8f, 15f };
    /** Share of a rock's height that is in the ground. */
    private static final float SUNK = .08f;

    private static final float PANE_THICK  = 0.15f;
    private static final float FLOOR_HALF  = 1000f;

    private static final float[] NO_TURN = { 1, 0, 0,  0, 1, 0,  0, 0, 1 };

    /** The colours that stones are shown in: a pale grey and a slate, as in the rock gallery. */
    private static final RockCharacter.Stone PALE  = new RockCharacter.Stone(0xC4C6C3, 0x939799);
    private static final RockCharacter.Stone SLATE = new RockCharacter.Stone(0x87909C, 0x545D68);

    private final List<StoneRecipe> stones;
    /** Layer of each stone's textures, by part. */
    private final int[][] layers;
    private final Shown[] rocks = new Shown[WIDTH.length];

    private StoneShader    shader;
    private StoneShader    shadowShader;
    private RockShader     floorShader;
    private MeshPool       pool;
    private TexturePool    textures;
    private MeshPool.Range floor;
    private MeshPool.Range pane;
    private MeshPool.Range smallPane;

    StoneGalleryRenderer(List<StoneRecipe> stones) {
        this.stones = stones;
        this.layers = new int[stones.size()][StoneRecipe.Part.values().length];
    }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation and uploads (GL thread) ----------------------------

    @Override
    public void init(GpuScope gpu) {
        shader       = gpu.own(StoneShader.lit(PALE, SLATE), StoneShader::exit);
        shadowShader = gpu.own(StoneShader.shadow(), StoneShader::exit);
        floorShader  = gpu.own(new RockShader(), RockShader::exit);
        pool         = gpu.own(new MeshPool(RockVertices.STRIDE, RockVertices.LAYOUT), MeshPool::dispose);

        int count = 0;
        for (StoneRecipe stone : stones) count += stone.across() == null ? 2 : 3;
        textures = gpu.own(new TexturePool(StoneMaker.TEXELS, count), TexturePool::dispose);

        floor     = add(floorMesh());
        pane      = add(box(4f, 4f, PANE_THICK));
        smallPane = add(box(1f, 1f, PANE_THICK));
    }

    void uploadTexture(int stone, StoneRecipe.Part part, Texture texture) {
        if (texture == null) return;
        layers[stone][part.ordinal()] = textures.add(texture.levels());
    }

    void uploadMesh(int which, Mesh mesh) {
        if (mesh == null) return;
        MeshPool.Range[] ranges = new MeshPool.Range[mesh.levels().size()];
        double[]         cells  = new double[ranges.length];
        float            scale  = WIDTH[which] / (mesh.max()[0] - mesh.min()[0]);
        for (int i = 0; i < ranges.length; i++) {
            Level level = mesh.levels().get(i);
            ranges[i] = pool.add(level.vertices(), level.indices());
            cells[i]  = level.cell() * scale;
        }
        rocks[which] = new Shown(ranges, cells, scale, mesh.min(), mesh.max(), frameOf(mesh.bed()));
    }

    private MeshPool.Range add(RockMesh mesh) {
        return pool.add(RockVertices.vertices(mesh), RockVertices.indices(mesh));
    }

    /** A rotation whose second column is the beds' normal, column by column. */
    private static float[] frameOf(float[] up) {
        // x level: up x (0, 0, 1)
        float  x = up[1], y = -up[0];
        double length = Math.sqrt(x * x + y * y);
        x /= (float) length;
        y /= (float) length;
        return new float[] {x, y, 0,  up[0], up[1], up[2],
                y * up[2], -x * up[2], x * up[1] - y * up[0]};
    }

    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public void draw(RenderFrame frame) {
        // Positions are relative to the camera, so each mesh moves instead of the view.
        Vec3f camera = frame.view().cameraPos();
        pool.bind();

        floorShader.startShader();
        floorShader.loadRock(-camera.x(), -camera.y(), -camera.z(), 1f, NO_TURN, RockShader.SAND_TINT);
        pool.draw(floor, frame.sight(), -camera.x(), -camera.y(), -camera.z(), 1f);
        floorShader.stopShader();

        textures.bind(StoneShader.TEXTURES);
        drawStones(shader, frame.sight(), camera, frame.height(), frame.view().projection().m11());
        glBindVertexArray(0);
    }

    @Override
    public void renderShadow(ShadowFrame shadow) {
        pool.bind();
        drawStones(shadowShader, shadow.sight(), shadow.view().cameraPos(), shadow.height(), shadow.view().projection().m11());
        glBindVertexArray(0);
    }

    private void drawStones(StoneShader with, Sight sight, Vec3f camera, int frameHeight, float projectionY) {
        with.startShader();
        for (int i = 0; i < stones.size(); i++) {
            StoneRecipe stone  = stones.get(i);
            int         detail = layers[i][StoneRecipe.Part.DETAIL.ordinal()];
            int         across = stone.across() == null ? detail : layers[i][StoneRecipe.Part.ACROSS.ordinal()];
            int         large  = layers[i][StoneRecipe.Part.LARGE.ordinal()];
            float[]     at     = StoneGalleryFeature.place(i);
            float       x      = at[0] - camera.x(), y = -camera.y(), z = at[1] - camera.z();

            // The same seed for every stone's copy of a piece, so that all lie alike on their textures.
            drawRock(with, sight, stone, detail, across, large, WALL, 11, x, y, z, frameHeight, projectionY);
            drawRock(with, sight, stone, detail, across, large, BOULDER, 23, x - 4.5f, y, z + FRONT,
                    frameHeight, projectionY);

            loadStone(with, stone, detail, across, large, 37);
            with.loadMesh(x + 3f, y, z + FRONT, 1f, NO_TURN, NO_TURN);
            pool.draw(pane, sight, x + 3f, y, z + FRONT, 1f);
            loadStone(with, stone, detail, across, large, 41);
            with.loadMesh(x + 6.5f, y, z + FRONT + 3f, 1f, NO_TURN, NO_TURN);
            pool.draw(smallPane, sight, x + 6.5f, y, z + FRONT + 3f, 1f);
        }
        with.stopShader();
    }

    /** The depth alone has no textures, and so nothing to be told of them. */
    private void loadStone(StoneShader with, StoneRecipe stone, int detail, int across, int large, int seed) {
        if (with == shader) with.loadStone(detail, across, large, stone.dark(), !stone.directed(), seed);
    }

    private void drawRock(StoneShader with, Sight sight, StoneRecipe stone, int detail, int across, int large, int which,
                          int seed, float x, float y, float z, int frameHeight, float projectionY) {
        Shown rock = rocks[which];
        if (rock == null) return;
        // to the box round the rock, as it is large beside the distances it is seen from
        double dx = outside(-x, rock.min()[0] * rock.scale(), rock.max()[0] * rock.scale());
        double dy = outside(-y, rock.min()[1] * rock.scale(), rock.max()[1] * rock.scale());
        double dz = outside(-z, rock.min()[2] * rock.scale(), rock.max()[2] * rock.scale());
        int level = RockGalleryRenderer.level(Math.sqrt(dx * dx + dy * dy + dz * dz), rock.cellSizes(),
                frameHeight, projectionY);
        float sunk = SUNK * (rock.max()[1] - rock.min()[1]);
        loadStone(with, stone, detail, across, large, seed);
        float foot = y - (rock.min()[1] + sunk) * rock.scale();
        with.loadMesh(x, foot, z, rock.scale(), NO_TURN, rock.beds());
        pool.draw(rock.levels()[level], sight, x, foot, z, rock.scale());
    }

    private static double outside(double p, double min, double max) {
        return Math.max(0, Math.max(min - p, p - max));
    }

    // ---- Floor and panes --------------------------------------------------

    private static RockMesh floorMesh() {
        float h = FLOOR_HALF;
        float[] positions = { -h, 0, -h,   h, 0, -h,   h, 0, h,   -h, 0, h };
        float[] normals   = { 0, 1, 0,     0, 1, 0,    0, 1, 0,   0, 1, 0 };
        int[]   indices   = { 3, 2, 1,  3, 1, 0 };
        return new RockMesh(positions, normals, new float[4], indices, 0);
    }

    /** A flat block standing on y = 0, its large face towards +z, with sharp edges. */
    private static RockMesh box(float width, float height, float thick) {
        float[] half      = { width / 2, height / 2, thick / 2 };
        float[] positions = new float[6 * 4 * 3];
        float[] normals   = new float[positions.length];
        int[]   indices   = new int[6 * 6];
        int[][] corners   = { {-1, -1}, {1, -1}, {1, 1}, {-1, 1} };
        for (int face = 0; face < 6; face++) {
            int axis = face / 2, side = face % 2 == 0 ? 1 : -1;
            // the two other axes, in the order that turns anticlockwise seen from outside
            int u = (axis + (side > 0 ? 1 : 2)) % 3, v = (axis + (side > 0 ? 2 : 1)) % 3;
            for (int c = 0; c < 4; c++) {
                int at = (face * 4 + c) * 3;
                positions[at + axis] = side * half[axis];
                positions[at + u]    = corners[c][0] * half[u];
                positions[at + v]    = corners[c][1] * half[v];
                positions[at + 1]   += half[1];
                normals[at + axis]   = side;
            }
            int[] two = { 0, 1, 2, 0, 2, 3 };
            for (int i = 0; i < 6; i++) indices[face * 6 + i] = face * 4 + two[i];
        }
        return new RockMesh(positions, normals, new float[24], indices, 0);
    }
}
