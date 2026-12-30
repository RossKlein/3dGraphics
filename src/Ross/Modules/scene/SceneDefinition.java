package Ross.Modules.scene;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.LiveSettings;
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
 * @param next       the world whose sequence follows by itself once that of this one has ended, and gets ready while this one is shown; or null.
 *                   It fades in over the last picture of this one. For as long as it is not ready, this one comes to rest shortly before its end
 * @param nextFirst  whether this one is not shown before the next is ready, so that it can begin shortly before its end
 */
public record SceneDefinition(
        String name,
        SceneConfig config,
        Function<LiveSettings, MovementController> movement,
        Supplier<List<SceneFeature>> features,
        Supplier<List<PostProcessPass>> postPasses,
        Function<BooleanSupplier, SceneDefinition> prepare,
        Supplier<SceneDefinition> next,
        boolean nextFirst) {

    /** A recipe that nothing is known to follow. */
    public SceneDefinition(String name, SceneConfig config, Function<LiveSettings, MovementController> movement,
                           Supplier<List<SceneFeature>> features, Supplier<List<PostProcessPass>> postPasses,
                           Function<BooleanSupplier, SceneDefinition> prepare) {
        this(name, config, movement, features, postPasses, prepare, null, false);
    }

    /** A recipe that is complete as it is. */
    public SceneDefinition(String name, SceneConfig config, Function<LiveSettings, MovementController> movement,
                           Supplier<List<SceneFeature>> features, Supplier<List<PostProcessPass>> postPasses) {
        this(name, config, movement, features, postPasses, null, null, false);
    }

    public SceneDefinition followedBy(Supplier<SceneDefinition> next) {
        return new SceneDefinition(name, config, movement, features, postPasses, prepare, next, nextFirst);
    }

    /** The same, but not shown before what follows it is ready. */
    public SceneDefinition onceNextIsReady() {
        return new SceneDefinition(name, config, movement, features, postPasses, prepare, next, true);
    }
}
