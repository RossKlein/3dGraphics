package Ross.Instance.features.clouds;

import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.weather.WeatherMap;

/** The clouds of a world and their shade on it. What there is of them the {@link Ross.Modules.weather.Weather} says. */
public final class CloudFeature implements SceneFeature {

    private final CloudRenderer renderer = new CloudRenderer();

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        loader.load("weather map", cancelled -> WeatherMap.make(), renderer::upload);
    }
}
