package Ross.Instance;

import Ross.Instance.features.rocks.RockGalleryFeature;
import Ross.Instance.features.sea.SeaRenderer;
import Ross.Instance.features.sky.SkyRenderer;
import Ross.Instance.features.teapot.TeapotFeature;
import Ross.Instance.features.terrain.TerrainFeature;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GodRaysPass;
import Ross.Modules.rock.RockSettings;
import Ross.Modules.scene.SceneDefinition;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.view.FreeFly;
import Ross.Modules.view.Orbit;

import java.util.ArrayList;
import java.util.List;

/**
 * The worlds that can be loaded. Adding one means adding a recipe here and an entry
 * in {@code WorldKeys.WORLDS}, which gives it a key, a line in the HUD and a button
 * in the pause menu.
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

    public static final SceneDefinition GALLERY = new SceneDefinition(
            "gallery",
            SceneConfig.GALLERY,
            settings -> new FreeFly(SceneConfig.GALLERY.flySpeed(), settings.mouseSensitivity()),
            () -> List.of(
                    SceneFeature.drawing(new SkyRenderer()),
                    new RockGalleryFeature(galleryRocks())),
            () -> List.of());

    private Worlds() { }

    /** A row of six stacks in each style, then a row of smaller rocks to lie around them. */
    private static List<RockSettings> galleryRocks() {
        List<RockSettings> styles = List.of(RockSettings.LAYERED, RockSettings.WORN, RockSettings.COLUMNS);
        List<RockSettings> rocks  = new ArrayList<>();
        for (RockSettings style : styles) {
            for (int seed = 1; seed <= 6; seed++) rocks.add(style.withSeed(seed));
        }
        for (RockSettings style : styles) {
            rocks.add(style.withShape(RockSettings.Shape.BOULDER).withSize(16).withSeed(7));
            rocks.add(style.withShape(RockSettings.Shape.OUTCROP).withSeed(8));
        }
        return rocks;
    }
}
