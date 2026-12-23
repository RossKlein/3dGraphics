package Ross.Instance.features.terrain;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.TerrainShader;
import Ross.Modules.world.HeightmapGenerator;
import Ross.Modules.world.TerrainRing;
import Ross.Modules.world.World;
import Ross.textures.Texture;
import Ross.textures.TextureLoader;

import static org.lwjgl.opengl.GL33.*;

/**
 * Geometry clipmap terrain renderer.
 *
 * <h3>Architecture</h3>
 * Five {@link TerrainRing} instances cover LOD levels 0–4.  Each ring is a
 * fixed {@code 255 × 255} quad grid backed by a {@code 256 × 256 RG32F}
 * toroidal texture storing (height, humidity) per cell.
 *
 * <p>As the camera moves, only the newly exposed strip of rows or columns is
 * recomputed and uploaded via {@code glTexSubImage2D} — {@code O(N)} work per
 * moved step, not {@code O(N²)}.  No dynamic allocation, no pool overflow,
 * no per-chunk state machine.</p>
 *
 * <h3>Rendering</h3>
 * Rings are drawn coarsest-first (LOD 4 → 0).  The depth test ensures finer
 * rings correctly overwrite coarser ones wherever they overlap.  Five draw
 * calls per frame total.
 *
 * <h3>Texturing</h3>
 * Texture unit 0 is the per-ring toroidal heightmap. Units 1-3 are the shared
 * PBR sand material (COL, NRM, AO), tiled at a fixed world-space scale so they
 * remain stable across all LOD levels.
 */
public final class TerrainRenderer implements RenderFeature {

    private final SceneConfig        config;
    private final HeightmapGenerator gen;

    private GpuScope      gpu;
    private TerrainShader shader;
    private TerrainRing[] rings;
    private Texture sandColour, sandNormals, sandOcclusion;

    public TerrainRenderer(SceneConfig config) {
        this.config = config;
        this.gen    = new HeightmapGenerator(config);
    }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation and uploads (GL thread) ---------------------------

    @Override
    public void init(GpuScope gpu) {
        this.gpu = gpu;
        shader   = gpu.own(new TerrainShader(config.biomes()), TerrainShader::exit);
        rings    = new TerrainRing[World.LOD_COUNT];
        for (int lod = 0; lod < World.LOD_COUNT; lod++) {
            rings[lod] = gpu.own(new TerrainRing(lod, gen), TerrainRing::dispose);
            rings[lod].initGL();
        }
    }

    /** Any thread, once {@link #init} has run. */
    TerrainRing.Heights sample(int lod, float camX, float camZ) {
        return rings[lod].sample(camX, camZ);
    }

    void upload(int lod, TerrainRing.Heights heights) {
        rings[lod].upload(heights);
    }

    void uploadColour(TextureLoader.Image image) {
        sandColour = gpu.own(TextureLoader.upload(image), Texture::dispose);
    }

    void uploadNormals(TextureLoader.Image image) {
        sandNormals = gpu.own(TextureLoader.upload(image), Texture::dispose);
    }

    void uploadOcclusion(TextureLoader.Image image) {
        sandOcclusion = gpu.own(TextureLoader.upload(image), Texture::dispose);
    }

    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public void draw(RenderFrame frame) {
        Vec3f camera = frame.view().cameraPos();
        float camX = camera.x();
        float camZ = camera.z();

        for (TerrainRing ring : rings) {
            ring.update(camX, camZ);
        }

        shader.startShader();
        // Bind shared PBR textures (units 1-3) once for all rings
        glActiveTexture(GL_TEXTURE1);
        sandColour.bind();
        glActiveTexture(GL_TEXTURE2);
        sandNormals.bind();
        glActiveTexture(GL_TEXTURE3);
        sandOcclusion.bind();

        // Render coarsest → finest
        for (int lod = World.LOD_COUNT - 1; lod >= 0; lod--) {
            TerrainRing ring = rings[lod];

            ring.bindTexture(0);   // binds to unit 0
            shader.loadRing(
                    ring.texOriginX, ring.texOriginZ,
                    ring.camRelCenterX(camX), ring.camRelCenterZ(camZ),
                    ring.step,
                    ring.originStepX(), ring.originStepZ()
            );
            ring.draw();
        }

        shader.stopShader();
    }
}
