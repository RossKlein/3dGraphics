package Ross.Instance.features.terrain;

import Ross.Modules.Job;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.made.MadeStore;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.soil.Sand;
import Ross.Modules.soil.SandRecipe;
import Ross.Modules.view.Tick;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.placement.RockTiles;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.stream.TerrainStore;
import Ross.Modules.world.terrain.stream.TerrainStreamer;

import java.util.List;

/**
 * The ground of a world. A {@link TerrainStreamer} has workers make the regions and tiles around the camera, and
 * {@link TerrainRenderer} draws what is finished. The ground around the start position is loaded first, so the
 * terrain is complete the first time it is seen. It also has the rocks of the ground placed, which another feature
 * draws, see {@link #rocks}, {@link #rockTiles} and {@link #drawnGround}.
 */
public final class TerrainFeature implements SceneFeature {

    private final MadeStore       shared;
    private final SceneConfig     config;
    private final TerrainStreamer streamer;
    private final TerrainRenderer renderer;
    private final TerrainStore    store;
    private final RockCatalog     rocks;

    /** @param shared by all worlds, which keeps the textures of the sands: they are the same in each */
    public TerrainFeature(MadeStore shared, SceneConfig config) {
        TerrainPipeline pipeline = new TerrainPipeline(config.seed());
        this.store    = new TerrainStore();
        this.rocks    = pipeline.rocks;
        this.shared   = shared;
        this.config   = config;
        this.streamer = new TerrainStreamer(pipeline, store);
        // The ground between the rocks is the same stone as they are.
        this.renderer = new TerrainRenderer(store, rocks.character().dry(), rocks.character().damp());
    }

    /** The rocks this ground is strewn with. */
    public RockCatalog rocks() { return rocks; }

    /** Where they lie, as far as it is worked out. */
    public RockTiles rockTiles() { return store; }

    /** What the land is around the camera, as far as it is worked out. */
    public Regions regions() { return store; }

    /** The ground as it is drawn, for them to run into. */
    public DrawnGround drawnGround() { return renderer; }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        Vec3f start = config.startPosition();
        loader.require(streamer.start(start.x(), start.z()));
        for (Sand sand : Sand.values()) {
            SandRecipe recipe = new SandRecipe(sand);
            loader.load("sand:" + recipe.id(),
                    cancelled -> shared.get(recipe, cancelled),
                    textures -> renderer.upload(sand, textures));
        }
    }

    @Override
    public List<Job> update(Tick tick) {
        Vec3f camera = tick.camera().position();
        return streamer.update(camera.x(), camera.z());
    }
}
