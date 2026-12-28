package Ross.Instance.features.terrain;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.PanoramaFrame;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ShadowFrame;
import Ross.Modules.shaders.TerrainShader;
import Ross.Modules.soil.Soil;
import Ross.Modules.soil.SoilTextures;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.texture.Texture;
import Ross.Modules.world.World;
import Ross.Modules.world.terrain.stream.TerrainStore;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.List;

import static org.lwjgl.opengl.GL33.*;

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
 * next to nothing, so there is no other culling.  For the same reason their depth alone comes first, which hides what stands
 * behind hills, and they are coloured once everything that covers them is there.  Towards its outer edge each ring morphs onto the next coarser one,
 * whose layer it therefore reads as well as its own.
 *
 * <p>The layers are also the {@link DrawnGround} of whatever else has to meet the ground as it is seen.
 */
public final class TerrainRenderer implements RenderFeature, DrawnGround {

    /** Metres beyond a shadow layer's box from which ground is still taken to cast into it. */
    private static final float SHADOW_REACH = 600f;

    private final TerrainStore store;

    private TerrainShader  shader;
    private TerrainShader  depth;
    private TerrainShader  panorama;
    private GroundTextures ground;
    private TerrainRing[]  rings;

    public TerrainRenderer(TerrainStore store) {
        this.store = store;
    }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation (GL thread) ---------------------------------------

    @Override
    public void init(GpuScope gpu) {
        shader = gpu.own(new TerrainShader(), TerrainShader::exit);
        depth  = gpu.own(TerrainShader.depth(), TerrainShader::exit);
        panorama = gpu.own(TerrainShader.panorama(), TerrainShader::exit);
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
        ground.blend(rings);
        measure(camera);
    }

    /** The points that the nearest ground is looked for among: every so many of the coarsest level's, so far to each side. */
    private static final int MEASURED = World.LOD_COUNT - 1, MEASURED_EVERY = 3, MEASURED_REACH = 6;
    /** Metres that the camera moves until it is looked for again. */
    private static final float MEASURED_ANEW = 8;

    private Vec3f measuredFrom;
    private float groundAway;

    @Override public float groundAway() { return groundAway; }

    private void measure(Vec3f camera) {
        if (measuredFrom != null && away(camera, measuredFrom.x(), measuredFrom.y(), measuredFrom.z()) < MEASURED_ANEW) return;
        measuredFrom = camera;
        int   spacing = World.LOD_STEP[MEASURED];
        int   midX    = Math.round(camera.x() / spacing), midZ = Math.round(camera.z() / spacing);
        float least   = Float.MAX_VALUE;
        for (int z = midZ - MEASURED_REACH * MEASURED_EVERY; z <= midZ + MEASURED_REACH * MEASURED_EVERY; z += MEASURED_EVERY) {
            for (int x = midX - MEASURED_REACH * MEASURED_EVERY; x <= midX + MEASURED_REACH * MEASURED_EVERY; x += MEASURED_EVERY) {
                TerrainTile tile = store.tile(TileKey.at(MEASURED, x, z));
                // Over deep water it is the sea that is seen, as it is where nothing has been made yet.
                float height = tile == null ? 0 : Math.max(0, tile.heights()[Math.floorMod(z, TileKey.SAMPLES) * TileKey.SAMPLES
                                                                             + Math.floorMod(x, TileKey.SAMPLES)]);
                least = Math.min(least, away(camera, x * spacing, height, z * spacing));
            }
        }
        groundAway = least;
    }

    private static float away(Vec3f from, float x, float y, float z) {
        x -= from.x();
        y -= from.y();
        z -= from.z();
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    @Override
    public void draw(RenderFrame frame) {
        glColorMask(false, false, false, false);
        drawRings(depth);
        glColorMask(true, true, true, true);
    }

    @Override public boolean drawsLast() { return true; }

    @Override
    public void drawLast(RenderFrame frame) {
        glDepthMask(false);
        glDepthFunc(GL_EQUAL);
        drawRings(shader);
        glDepthFunc(GL_LESS);
        glDepthMask(true);
    }

    private void drawRings(TerrainShader shader) {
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

    /** The rings that water mirrors where they are not on the screen, some 500 m to each side. */
    private static final int MIRRORED = 3;

    @Override
    public void renderPanorama(PanoramaFrame frame) {
        panorama.startShader();
        ground.bind();
        for (int lod = 0; lod < MIRRORED; lod++) {
            panorama.loadRing(lod);
            rings[lod].draw();
        }
        ground.unbind();
        panorama.stopShader();
    }

    // ---- For the water ----------------------------------------------------

    /** Metres between the points that water is looked for at, and that its least depth has to be. */
    private static final int   LOOKED_EVERY = 4;
    private static final float DEEP = .05f;
    /** Metres that a place at the bank counts as further away. */
    private static final float BANK = 6;

    /**
     * The water of a stream or pond that is nearest to the camera, by the finest tiles, rather not right at a bank.
     *
     * @return in the world, or null if there is none within so many metres
     */
    Vec3f waterNear(Vec3f camera, float metres) {
        int   midX = Math.round(camera.x() / LOOKED_EVERY), midZ = Math.round(camera.z() / LOOKED_EVERY), reach = (int) (metres / LOOKED_EVERY);
        Vec3f best = null;
        float least = metres;
        for (int iz = midZ - reach; iz <= midZ + reach; iz++) {
            for (int ix = midX - reach; ix <= midX + reach; ix++) {
                int x = ix * LOOKED_EVERY, z = iz * LOOKED_EVERY;
                if (Math.hypot(x - camera.x(), z - camera.z()) >= least) continue;
                float level = waterLevel(x, z);
                if (Float.isNaN(level)) continue;
                boolean bank = Float.isNaN(waterLevel(x - LOOKED_EVERY, z)) || Float.isNaN(waterLevel(x + LOOKED_EVERY, z))
                            || Float.isNaN(waterLevel(x, z - LOOKED_EVERY)) || Float.isNaN(waterLevel(x, z + LOOKED_EVERY));
                float away = away(camera, x, level, z) + (bank ? BANK : 0);
                if (away >= least) continue;
                least = away;
                best  = new Vec3f(x, level, z);
            }
        }
        return best;
    }

    /** Metres above the sea, or not a number where there is no water. */
    private float waterLevel(int x, int z) {
        TerrainTile tile = store.tile(TileKey.at(0, x, z));
        if (tile == null || tile.water() == null) return Float.NaN;
        int i = Math.floorMod(z, TileKey.SAMPLES) * TileKey.SAMPLES + Math.floorMod(x, TileKey.SAMPLES);
        return tile.water()[4 * i] < DEEP ? Float.NaN : tile.heights()[i] + tile.water()[4 * i];
    }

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
