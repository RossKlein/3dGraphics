package Ross.Instance.features.terrain;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.FarLandShader;
import Ross.Modules.shaders.FarShadeShader;
import Ross.Modules.world.World;
import Ross.Modules.world.terrain.far.FarLand;
import Ross.Modules.world.terrain.far.FarPiece;

import static org.lwjgl.opengl.GL46.*;

/**
 * Draws the {@link FarLand} in frames around the rings of the ground, each twice as wide and half as fine as the one within it. Its shadows are
 * worked out once and again only when the sun has moved.
 */
final class FarLandRenderer implements RenderFeature {

    // Fixed by layout qualifiers in the GLSL.
    private static final int COLOUR_UNIT = 26, LOOK_UNIT = 27, SUN_UNIT = 28, HEIGHT_UNIT = 25;

    /** They end 8, 16 and 32 km from the middle. */
    private static final int FRAMES = 3;

    /** The ring that the first of them goes around. */
    private static final int LAST_RING = World.LOD_COUNT - 1;

    /** Metres above the sea of what lies around the map. */
    private static final float OUTSIDE = -200;

    /** Cosine of the angle that the sun moves by until the shadows are worked out again. */
    private static final float SUN_STANDS = .999999f;

    /** Parts that it is uploaded in. */
    static final int STRIPS = 16;

    private final TerrainRenderer ground;

    private GpuScope         gpu;
    private boolean          there, seen;    // all of it uploaded, and shown before
    private volatile boolean shown;

    private FarLandShader  shader;
    private FarShadeShader shade;
    private int            heights, colours, looks, sunlit, mesh, corners, count;
    private int            firstX, firstZ;    // step of the map's first texel
    private Vec3f          shadeOf;           // where the sun stood for its shadows, or null if there are none yet

    FarLandRenderer(TerrainRenderer ground) { this.ground = ground; }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation and upload (GL thread) ----------------------------

    @Override
    public void init(GpuScope gpu) {
        shader  = gpu.own(new FarLandShader(), FarLandShader::exit);
        shade   = gpu.own(new FarShadeShader(), FarShadeShader::exit);
        this.gpu = gpu;
        int[] order = order();
        count   = order.length;
        corners = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        mesh    = gpu.own(glCreateVertexArrays(), id -> glDeleteVertexArrays(id));
        glNamedBufferData(corners, order, GL_STATIC_DRAW);
        glVertexArrayElementBuffer(mesh, corners);
    }

    private static int texture(GpuScope gpu, int format, int levels) {
        int id = gpu.own(glCreateTextures(GL_TEXTURE_2D), texture -> glDeleteTextures(texture));
        glTextureStorage2D(id, levels, format, FarLand.SIDE, FarLand.SIDE);
        glTextureParameteri(id, GL_TEXTURE_MIN_FILTER, levels > 1 ? GL_LINEAR_MIPMAP_LINEAR : GL_LINEAR);
        glTextureParameteri(id, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameteri(id, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTextureParameteri(id, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        if (levels > 1) glTextureParameterf(id, GL_TEXTURE_MAX_ANISOTROPY, 8);
        return id;
    }

    /** The triangles of a frame, turned and cut as those of the rings are. */
    private static int[] order() {
        int   side  = FarLandShader.SIDE, from = FarLandShader.HOLE_FROM + side / 2, to = FarLandShader.HOLE_TO + side / 2;
        int[] order = new int[6 * (side * side - (to - from) * (to - from))];
        int   n     = 0;
        for (int x = 0; x < side; x++) {
            for (int z = 0; z < side; z++) {
                if (x >= from && x < to && z >= from && z < to) continue;
                int a = x * (side + 1) + z, b = a + 1, c = a + side + 1, d = c + 1;
                for (int corner : new int[] {a, b, c, b, d, c}) order[n++] = corner;
            }
        }
        return order;
    }

    /** Copies a part of it in; it is there with the last of the {@link #STRIPS}, which come in their order. */
    void upload(FarLand land, int strip) {
        if (strip == 0) {
            // Not before it is needed, as it takes some 60 MB.
            heights = texture(gpu, GL_R32F, 1);
            colours = texture(gpu, GL_RGBA8, 6);
            looks   = texture(gpu, GL_RGBA8, 6);
            sunlit  = texture(gpu, GL_R8, 1);
            glTextureParameteri(heights, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_BORDER);
            glTextureParameteri(heights, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_BORDER);
            glTextureParameterfv(heights, GL_TEXTURE_BORDER_COLOR, new float[] {OUTSIDE, 0, 0, 0});
        }
        int side = FarLand.SIDE, rows = side / STRIPS, first = strip * rows, at = first * side * 4, bytes = rows * side * 4;
        glTextureSubImage2D(heights, 0, 0, first, side, rows, GL_RED, GL_FLOAT, land.heights().slice(at, bytes));
        glTextureSubImage2D(colours, 0, 0, first, side, rows, GL_RGBA, GL_UNSIGNED_BYTE, land.colours().slice(at, bytes));
        glTextureSubImage2D(looks, 0, 0, first, side, rows, GL_RGBA, GL_UNSIGNED_BYTE, land.looks().slice(at, bytes));
        if (strip < STRIPS - 1) return;
        glGenerateTextureMipmap(colours);
        glGenerateTextureMipmap(looks);
        firstX = land.firstStepX();
        firstZ = land.firstStepZ();
        // Texels have their points in their middles.
        ground.goOn(heights, (firstX - .5) * FarPiece.SPACING, (firstZ - .5) * FarPiece.SPACING, side * (double) FarPiece.SPACING);
        there = true;
    }

    /** From any thread. */
    void show() { shown = true; }
    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public void prepare(RenderFrame frame) {
        if (!there || !shown) return;
        if (!seen) ground.seenFromAbove();
        seen = true;
        Vec3f sun = frame.view().sunDir();
        if (shadeOf != null && shadeOf.x() * sun.x() + shadeOf.y() * sun.y() + shadeOf.z() * sun.z() > SUN_STANDS) return;
        shadeOf = sun;
        shade.startShader();
        shade.loadSun(sun);
        glBindTextureUnit(HEIGHT_UNIT, heights);
        glBindImageTexture(0, sunlit, 0, false, 0, GL_WRITE_ONLY, GL_R8);
        glDispatchCompute(FarLand.SIDE / FarShadeShader.GROUP, FarLand.SIDE / FarShadeShader.GROUP, 1);
        glMemoryBarrier(GL_TEXTURE_FETCH_BARRIER_BIT);
        glBindTextureUnit(HEIGHT_UNIT, 0);
        shade.stopShader();
    }

    @Override public void draw(RenderFrame frame) { }

    /** After all that hides it. */
    @Override public boolean drawsLast() { return seen; }

    @Override
    public void drawLast(RenderFrame frame) {
        TerrainRing last = ground.rings()[LAST_RING];
        Vec3f       eye  = frame.view().cameraPos();
        int         midX = last.originStepX() + World.RING_VERTS / 2, midZ = last.originStepZ() + World.RING_VERTS / 2;
        ground.bind();
        glBindTextureUnit(COLOUR_UNIT, colours);
        glBindTextureUnit(LOOK_UNIT, looks);
        glBindTextureUnit(SUN_UNIT, sunlit);
        shader.startShader();
        glBindVertexArray(mesh);
        for (int i = 0; i < FRAMES; i++) {
            // On points that the frame always has, so that it does not change its shape as it moves.
            int every = 1 << i, x = Math.floorDiv(midX, every) * every, z = Math.floorDiv(midZ, every) * every;
            shader.loadFrame((float) (x * (double) FarPiece.SPACING - eye.x()), (float) (z * (double) FarPiece.SPACING - eye.z()), x - firstX, z - firstZ, every);
            glDrawElements(GL_TRIANGLES, count, GL_UNSIGNED_INT, 0);
        }
        glBindVertexArray(0);
        shader.stopShader();
        for (int unit : new int[] {COLOUR_UNIT, LOOK_UNIT, SUN_UNIT}) glBindTextureUnit(unit, 0);
        ground.unbind();
    }
}
