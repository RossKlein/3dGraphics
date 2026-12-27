package Ross.Instance.features.terrain;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ShadowFrame;
import Ross.Modules.rock.RockCharacter;
import Ross.Modules.shaders.TerrainShader;
import Ross.Modules.soil.Soil;
import Ross.Modules.soil.SoilTextures;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.texture.Texture;
import Ross.Modules.world.World;
import Ross.Modules.world.terrain.stream.TerrainStore;

import java.util.List;

/**
 * Geometry clipmap terrain renderer.
 *
 * <h3>Architecture</h3>
 * One {@link TerrainRing} per LOD level. Each ring is a fixed {@code 255 × 255} quad grid backed by
 * {@code 256 × 256} texture layers of height and colour, which it copies from the finished tiles in a
 * {@link TerrainStore}. As the camera moves only the newly exposed strips are uploaded.
 *
 * <h3>Rendering</h3>
 * Rings are drawn finest first, which is nearest first, with one draw call per level: the graphics card then leaves out
 * the pixels of whatever ground nearer ground hides. Colouring pixels is nearly all that the ground costs, its triangles
 * next to nothing, so there is no other culling.  Towards its outer edge each ring morphs onto the next coarser one,
 * whose layer it therefore reads as well as its own.
 *
 * <p>The layers are also the {@link DrawnGround} of whatever else has to meet the ground as it is seen.
 */
public final class TerrainRenderer implements RenderFeature, DrawnGround {

    /** Metres beyond a shadow layer's box from which ground is still taken to cast into it. */
    private static final float SHADOW_REACH = 600f;

    private final TerrainStore store;
    private final RockCharacter.Stone dry, damp;

    private TerrainShader  shader;
    private TerrainShader  depth;
    private GroundTextures ground;
    private TerrainRing[]  rings;

    /**
     * @param dry  the world's stone in arid places
     * @param damp its stone in humid ones
     */
    public TerrainRenderer(TerrainStore store, RockCharacter.Stone dry, RockCharacter.Stone damp) {
        this.store = store;
        this.dry   = dry;
        this.damp  = damp;
    }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation (GL thread) ---------------------------------------

    @Override
    public void init(GpuScope gpu) {
        shader = gpu.own(new TerrainShader(dry, damp), TerrainShader::exit);
        depth  = gpu.own(TerrainShader.shadow(), TerrainShader::exit);
        ground = new GroundTextures();
        ground.init();
        gpu.own(ground, GroundTextures::dispose);
        rings  = new TerrainRing[World.LOD_COUNT];
        for (int lod = 0; lod < World.LOD_COUNT; lod++) {
            rings[lod] = gpu.own(new TerrainRing(lod, ground), TerrainRing::dispose);
            rings[lod].initGL();
        }
    }

    /** Gives the ground the look of one of its soils, which has to come before it is first drawn. */
    public void upload(Soil soil, SoilTextures textures) { ground.upload(soil, textures); }

    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public void prepare(RenderFrame frame) {
        Vec3f camera = frame.view().cameraPos();
        float camX = camera.x();
        float camZ = camera.z();

        for (TerrainRing ring : rings) {
            ring.update(store, camX, camZ);
        }

        ground.place(rings, camX, camZ);
    }

    @Override
    public void draw(RenderFrame frame) {
        shader.startShader();
        ground.bind();

        for (int lod = 0; lod < World.LOD_COUNT; lod++) {
            shader.loadRing(lod);
            rings[lod].draw();
        }

        ground.unbind();
        shader.stopShader();
    }

    @Override
    public void renderShadow(ShadowFrame shadow) {
        depth.startShader();
        ground.bind();
        for (int lod = World.LOD_COUNT - 1; lod >= 0; lod--) {
            // A ring is a frame about a hole; one whose hole is wider than any shadow into the box is long is left out.
            float hole = (TerrainRing.IHW / 2) * (float) World.LOD_STEP[lod];
            if (lod > 0 && hole > 1.5f * shadow.radius() + SHADOW_REACH) continue;
            depth.loadRing(lod);
            rings[lod].draw();
        }
        ground.unbind();
        depth.stopShader();
    }

    // ---- For the water ----------------------------------------------------

    /** From {@link #init} on. */
    TerrainRing[] rings() { return rings; }

    // ---- The drawn ground, for other features -----------------------------

    /** Good from the first draw on; until the next one it shows the ground as last drawn. */
    @Override public void bind() { ground.bind(); }

    @Override public void unbind() { ground.unbind(); }

    /** The ring that is asked what lies where: its points are close enough together, and it reaches further than grass does. */
    private static final int ASKED = 2;

    @Override
    public int kinds(float minX, float minZ, float maxX, float maxZ) { return rings[ASKED].kinds(minX, minZ, maxX, maxZ); }

    @Override
    public boolean wet(float minX, float minZ, float maxX, float maxZ) { return rings[ASKED].wet(minX, minZ, maxX, maxZ); }

    /** The rings that waves wash over: nobody can tell on those further out. */
    private static final int WASHED = 4;

    @Override
    public int coastSquares(int[] into) {
        int count = 0;
        for (int lod = 0; lod < WASHED; lod++) count = rings[lod].coastSquares(into, count);
        return count / 3;
    }

    @Override public int waterTexture() { return ground.waterTex(); }

    @Override public void use(List<StoneRecipe> stones) { ground.use(stones); }

    @Override
    public void upload(int slot, StoneRecipe.Part part, Texture texture) { ground.upload(slot, part, texture); }
}
