package Ross.Modules.scene;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.UserSettings;
import Ross.Modules.render.PostProcessPass;
import Ross.Modules.view.MovementController;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The recipe for a world. It can be loaded any number of times, so its functions must return new objects every time.
 *
 * <p>A recipe whose config is only known after some work, such as looking for a place to start, has a
 * {@code prepare} step: it runs on a worker and returns the recipe that is then loaded instead. The other functions of
 * such a recipe are not used.
 *
 * @param name       shown in errors and in the names of jobs
 * @param movement   how the camera moves
 * @param features   what the world contains; within a {@link Ross.Modules.render.RenderStage} drawn in this order
 * @param postPasses applied to the finished picture in this order, before the UI
 * @param prepare    given a supplier that turns true once the world is no longer wanted, returns the recipe to load;
 *                   null if this recipe is complete as it is
 */
public record SceneDefinition(
        String name,
        SceneConfig config,
        Function<UserSettings, MovementController> movement,
        Supplier<List<SceneFeature>> features,
        Supplier<List<PostProcessPass>> postPasses,
        Function<BooleanSupplier, SceneDefinition> prepare) {

    /** A recipe that is complete as it is. */
    public SceneDefinition(String name, SceneConfig config, Function<UserSettings, MovementController> movement,
                           Supplier<List<SceneFeature>> features, Supplier<List<PostProcessPass>> postPasses) {
        this(name, config, movement, features, postPasses, null);
    }
}
