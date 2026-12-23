package Ross.Modules.scene;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.UserSettings;
import Ross.Modules.render.PostProcessPass;
import Ross.Modules.view.MovementController;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The recipe for a world. It can be loaded any number of times, so its functions must return new objects every time.
 *
 * @param name       shown in errors and in the names of jobs
 * @param movement   how the camera moves
 * @param features   what the world contains; within a {@link Ross.Modules.render.RenderStage} drawn in this order
 * @param postPasses applied to the finished picture in this order, before the UI
 */
public record SceneDefinition(
        String name,
        SceneConfig config,
        Function<UserSettings, MovementController> movement,
        Supplier<List<SceneFeature>> features,
        Supplier<List<PostProcessPass>> postPasses) { }
