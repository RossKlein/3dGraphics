package Ross.Instance.features.terrain;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.world.World;
import Ross.textures.TextureLoader;

/**
 * The ground of a world. Loads the sand textures and the heights around the
 * start position, so the terrain is complete the first time it is seen; after
 * that {@link TerrainRenderer} follows the camera by itself.
 */
public final class TerrainFeature implements SceneFeature {

    private static final String TEX_ROOT = "/test/GroundSand005/GroundSand005_";

    private final SceneConfig     config;
    private final TerrainRenderer renderer;

    public TerrainFeature(SceneConfig config) {
        this.config   = config;
        this.renderer = new TerrainRenderer(config);
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        loader.load("terrain:sand-colour",
                cancelled -> TextureLoader.decode(TEX_ROOT + "COL_2K.jpg", 3),
                renderer::uploadColour);
        loader.load("terrain:sand-normals",
                cancelled -> TextureLoader.decode(TEX_ROOT + "NRM_2K.jpg", 3),
                renderer::uploadNormals);
        loader.load("terrain:sand-occlusion",
                cancelled -> TextureLoader.decode(TEX_ROOT + "AO_2K.jpg", 3),
                renderer::uploadOcclusion);

        Vec3f start = config.startPosition();
        for (int i = 0; i < World.LOD_COUNT; i++) {
            int lod = i;
            loader.load("terrain:ring" + lod,
                    cancelled -> renderer.sample(lod, start.x(), start.z()),
                    heights -> renderer.upload(lod, heights));
        }
    }
}
