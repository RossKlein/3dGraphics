package Ross.Instance.features.terrain;

import Ross.Modules.Job;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.made.MadeStore;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.physics.PhysicsFeature;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.scatter.Squares;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.soil.Soil;
import Ross.Modules.soil.SoilRecipe;
import Ross.Modules.view.Tick;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.region.Biome;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.stream.Anchor;
import Ross.Modules.world.terrain.stream.LandBelow;
import Ross.Modules.world.terrain.stream.TerrainStore;
import Ross.Modules.world.terrain.stream.TerrainStreamer;

import java.util.ArrayList;
import java.util.List;

/**
 * The ground of a world. A {@link TerrainStreamer} has workers make the regions and tiles around the camera and wherever else ground is held, see {@link #hold}, and
 * {@link TerrainRenderer} draws what is finished. The ground around the start position is loaded first, so the
 * terrain is complete the first time it is seen. It also has placed what is strewn over the ground, such as
 * the rocks, which other features draw, see {@link #rocks}, {@link #squares} and {@link #drawnGround}.
 */
public final class TerrainFeature implements SceneFeature {

    private final MadeStore       shared;
    private final SceneConfig     config;
    private final TerrainStreamer streamer;
    private final TerrainRenderer renderer;
    private final TerrainStore    store;
    private final RockCatalog     rocks;
    private final TerrainPipeline pipeline;

    /** Places that it has the ground around besides that of the camera. Owned by the update thread. */
    private final List<Anchor>    held = new ArrayList<>();

    /**
     * @param shared by all worlds, which keeps the textures of the soils: they are the same in each
     */
    public TerrainFeature(MadeStore shared, SceneConfig config) {
        this.pipeline = new TerrainPipeline(config.seed());
        this.store    = new TerrainStore();
        this.rocks    = pipeline.rocks;
        this.shared   = shared;
        this.config   = config;
        this.streamer = new TerrainStreamer(pipeline, store);
        this.renderer = new TerrainRenderer(store);
    }

    /** The rocks this ground is strewn with. */
    public RockCatalog rocks() { return rocks; }

    /** What lies where, as far as it is worked out. */
    public Squares squares() { return store; }

    /** What the land is around the camera, as far as it is worked out. */
    public Regions regions() { return store; }

    /** The ground as it is drawn, for them to run into. */
    public DrawnGround drawnGround() { return renderer; }

    /** The land beyond it, to be drawn after it. Made once and kept in the store of the world. */
    public FarLandFeature farLand(MadeStore world) { return new FarLandFeature(world, pipeline, config.seed(), renderer); }

    /** Has all the ground around a place from now on, and what stands on it, wherever the camera goes. Update thread. */
    public void hold(Anchor place) { held.add(place); }

    /** How much of that is there, 0 to 1, and whether some of it never will be. */
    public float   made(Anchor place)   { return streamer.made(place); }
    public boolean failed(Anchor place) { return streamer.failed(place); }

    /** The same, to be asked for at single places. One of its own for each that asks. */
    public LandBelow below() { return new LandBelow(store::tile); }

    /** The water of its streams and ponds, to be drawn after the sea. */
    public RenderFeature water() { return new WaterRenderer(renderer); }

    @Override public RenderFeature renderer() { return renderer; }

    @Override public PhysicsFeature<?> physics() { return new GroundPhysics(store::tile); }

    @Override
    public String landAt(Vec3f place) {
        Biome biome = store.biomeAt(place.x(), place.z());
        return biome == null ? null : biome.title;
    }

    @Override
    public void load(FeatureLoader loader) {
        loader.require(streamer.start(Anchor.at(config.startPosition())));
        for (Soil soil : Soil.values()) {
            SoilRecipe recipe = new SoilRecipe(soil);
            loader.load("soil:" + recipe.id(),
                    cancelled -> shared.get(recipe, cancelled),
                    textures -> renderer.upload(soil, textures));
        }
    }

    @Override
    public List<Job> update(Tick tick) {
        // What is drawn comes first, as holes in it would be seen.
        List<Anchor> anchors = new ArrayList<>();
        anchors.add(Anchor.at(tick.centre()));
        anchors.addAll(held);
        return streamer.update(anchors);
    }
}
