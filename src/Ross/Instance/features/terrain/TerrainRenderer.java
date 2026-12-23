package Ross.Instance.features.terrain;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.rock.RockCharacter;
import Ross.Modules.shaders.TerrainShader;
import Ross.Modules.world.World;
import Ross.Modules.world.terrain.stream.TerrainStore;

/**
 * Geometry clipmap terrain renderer.
 *
 * <h3>Architecture</h3>
 * One {@link TerrainRing} per LOD level. Each ring is a fixed {@code 255 × 255} quad grid backed by
 * {@code 256 × 256} textures of height and colour, which it copies from the finished tiles in a
 * {@link TerrainStore}. As the camera moves only the newly exposed strips are uploaded.
 *
 * <h3>Rendering</h3>
 * Rings are drawn coarsest-first.  The depth test ensures finer rings correctly overwrite coarser ones wherever
 * they overlap, with one draw call per level.  Towards its outer edge each ring morphs onto the next coarser one,
 * whose textures it therefore reads as well as its own.
 */
public final class TerrainRenderer implements RenderFeature {

    private final TerrainStore store;
    private final RockCharacter.Stone dry, damp;

    private TerrainShader shader;
    private TerrainRing[] rings;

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
        rings  = new TerrainRing[World.LOD_COUNT];
        for (int lod = 0; lod < World.LOD_COUNT; lod++) {
            rings[lod] = gpu.own(new TerrainRing(lod), TerrainRing::dispose);
            rings[lod].initGL();
        }
    }

    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public void draw(RenderFrame frame) {
        Vec3f camera = frame.view().cameraPos();
        float camX = camera.x();
        float camZ = camera.z();

        for (TerrainRing ring : rings) {
            ring.update(store, camX, camZ);
        }

        shader.startShader();

        // Render coarsest → finest
        for (int lod = World.LOD_COUNT - 1; lod >= 0; lod--) {
            TerrainRing ring = rings[lod];

            boolean morphs = lod + 1 < World.LOD_COUNT;
            // The outermost ring binds its own again, so that the coarser units are always valid.
            TerrainRing coarser = morphs ? rings[lod + 1] : ring;

            ring.bindTextures(0);
            coarser.bindTextures(2);
            shader.loadRing(
                    ring.texOriginX(), ring.texOriginZ(),
                    ring.camRelCenterX(camX), ring.camRelCenterZ(camZ),
                    ring.step,
                    ring.originStepX(), ring.originStepZ(),
                    morphs
            );
            ring.draw();
        }

        shader.stopShader();
    }
}
