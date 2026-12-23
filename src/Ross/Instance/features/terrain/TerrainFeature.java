package Ross.Instance.features.terrain;

import Ross.Modules.Job;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.view.Tick;
import Ross.Modules.world.region.RegionGenerator;
import Ross.Modules.world.surface.Surface;
import Ross.Modules.world.tiles.TerrainStore;
import Ross.Modules.world.tiles.TerrainStreamer;

import java.util.List;

/**
 * The ground of a world. A {@link TerrainStreamer} has workers make the regions and tiles around the camera, and
 * {@link TerrainRenderer} draws what is finished. The ground around the start position is loaded first, so the
 * terrain is complete the first time it is seen.
 */
public final class TerrainFeature implements SceneFeature {

    private final SceneConfig     config;
    private final TerrainStreamer streamer;
    private final TerrainRenderer renderer;

    public TerrainFeature(SceneConfig config) {
        TerrainStore store = new TerrainStore();
        this.config   = config;
        this.streamer = new TerrainStreamer(new RegionGenerator(config.seed()), new Surface(config.seed()), store);
        this.renderer = new TerrainRenderer(store);
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        Vec3f start = config.startPosition();
        loader.require(streamer.update(start.x(), start.z()));
    }

    @Override
    public List<Job> update(Tick tick) {
        Vec3f camera = tick.camera().position();
        return streamer.update(camera.x(), camera.z());
    }
}
