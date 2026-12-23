package Ross.Instance;

import Ross.Instance.features.sea.SeaRenderer;
import Ross.Instance.features.sky.SkyRenderer;
import Ross.Instance.features.teapot.TeapotFeature;
import Ross.Instance.features.terrain.TerrainFeature;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GodRaysPass;
import Ross.Modules.scene.SceneDefinition;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.view.FreeFly;
import Ross.Modules.view.Orbit;

import java.util.List;

/**
 * The worlds that can be loaded. Adding one means adding a recipe here and a key
 * for it in {@code overlay/WorldKeys}.
 */
public final class Worlds {

    public static final SceneDefinition OVERWORLD = new SceneDefinition(
            "overworld",
            SceneConfig.OVERWORLD,
            settings -> new FreeFly(SceneConfig.OVERWORLD.flySpeed(), settings.mouseSensitivity()),
            () -> List.of(
                    SceneFeature.drawing(new SkyRenderer()),
                    new TerrainFeature(SceneConfig.OVERWORLD),
                    SceneFeature.drawing(new SeaRenderer())),
            () -> List.of(new GodRaysPass()));

    public static final SceneDefinition TEAPOT = new SceneDefinition(
            "teapot",
            SceneConfig.TEAPOT,
            settings -> new Orbit(new Vec3f(0f, 0f, 0f), settings.mouseSensitivity()),
            () -> List.of(
                    SceneFeature.drawing(new SkyRenderer()),
                    new TeapotFeature()),
            () -> List.of());

    private Worlds() { }
}
