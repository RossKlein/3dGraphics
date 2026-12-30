package Ross.Instance;

import Ross.Instance.overlay.ControlsHud;
import Ross.Instance.overlay.WorldKeys;
import Ross.Modules.JobModule;
import Ross.Modules.config.EngineConfig;
import Ross.Modules.config.LiveSettings;
import Ross.Modules.scene.SceneDefinition;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.scene.SceneManager;

import java.nio.file.Path;

public class Main {

    public static void main(String[] args) {
        // Before anything is created, so that a mistyped argument ends the program at once.
        SceneDefinition first = firstWorld(args);

        // Kept in the working directory, like worlds/ and profiles/.
        LiveSettings settings   = LiveSettings.open(Path.of("settings.properties"));
        JobModule    taskmaster = new JobModule(EngineConfig.DEFAULT, settings);
        SceneManager scenes     = new SceneManager(taskmaster.scheduler, settings);

        // Controls:
        //   W/A/S/D        move         Q/E          up/down
        //   [ / ]          fly slower / faster, while held
        //   Mouse          look         Scroll       zoom
        //                  (teapot world: the mouse circles the model, the wheel moves closer or further)
        //   F1 / F2 / F3   overworld / teapot world / rock gallery, also buttons in the pause menu
        //   F4             a new world from a random seed, also in the pause menu
        //   F5             the stone gallery, also in the pause menu
        //   F11            the grass gallery, also in the pause menu
        //   F12            the opening from its start, which leads into the dive, also in the pause menu; there Space holds it, the arrow keys wind it, R begins anew
        //   O              the last 3 s of the opening, once the land is ready for the dive, for finding faults in how they join
        //   N              the dive from high above the sea into an egg in a nest by the coast of the same world, which stays loaded, also in the pause menu; the keys are
        //                  those of the opening, and F takes over at any time
        //   B              the nest: 1.2 m across, or a third larger
        //   - / =          time of day, 15 minutes a press
        //   F6             shadows off and on
        //   M              the map: small, large, none
        //   Esc            toggle pause menu, which has the settings
        //   Enter          the profiler: show, then hold still to click on it, then hide
        //   Tab            in the profiler, between an average frame and the slowest
        //   Backspace      in the profiler, start over
        //
        // Arguments:
        //   seed=<hex>     start in the world of that seed, as shown on screen
        //
        // Font setup (required for ControlsHud text):
        //   Place Roboto-Regular.ttf in res/ui/fonts/  (see README.txt there)
        //   Build the native lib: cd native && ./build.sh

        // Overlays stay when the world changes, and draw in this order.
        scenes.addOverlay(SceneFeature.drawing(new ControlsHud(taskmaster, scenes)));
        scenes.addOverlay(new WorldKeys(scenes));

        scenes.request(first);
        taskmaster.start(scenes);
    }

    /** The world to start in: the usual overworld, unless an argument names a seed. */
    private static SceneDefinition firstWorld(String[] args) {
        SceneDefinition world = Worlds.OVERWORLD;
        for (String arg : args) {
            if (!arg.startsWith("seed=")) {
                throw new IllegalArgumentException("Unknown argument '" + arg + "'; only seed=<hex> is understood");
            }
            long seed = Long.parseUnsignedLong(arg.substring("seed=".length()), 16);
            System.out.println("[World] seed=" + Long.toHexString(seed));
            world = Worlds.overworld(seed);
        }
        return world;
    }
}
