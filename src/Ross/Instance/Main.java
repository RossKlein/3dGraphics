package Ross.Instance;

import Ross.Instance.overlay.ControlsHud;
import Ross.Instance.overlay.FlamegraphOverlay;
import Ross.Instance.overlay.WorldKeys;
import Ross.Modules.JobModule;
import Ross.Modules.config.EngineConfig;
import Ross.Modules.config.UserSettings;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.scene.SceneManager;

public class Main {

    public static void main(String[] args) {
        UserSettings settings   = UserSettings.DEFAULT;
        JobModule    taskmaster = new JobModule(EngineConfig.DEFAULT, settings);
        SceneManager scenes     = new SceneManager(taskmaster.scheduler, settings);

        // Controls:
        //   W/A/S/D        move         Q/E          up/down
        //   Mouse          look         Scroll       zoom
        //                  (teapot world: the mouse circles the model, the wheel moves closer or further)
        //   F1 / F2 / F3   overworld / teapot world / rock gallery, also buttons in the pause menu
        //   - / =          time of day, 15 minutes a press
        //   Esc            toggle pause menu
        //   Enter (hold)   capture the profiler
        //   Backspace      reset the profiler
        //
        // Font setup (required for ControlsHud text):
        //   Place Roboto-Regular.ttf in res/ui/fonts/  (see README.txt there)
        //   Build the native lib: cd native && ./build.sh

        // Overlays stay when the world changes, and draw in this order.
        scenes.addOverlay(SceneFeature.drawing(new ControlsHud(taskmaster, scenes)));
        scenes.addOverlay(new FlamegraphOverlay(taskmaster.window));
        scenes.addOverlay(new WorldKeys(scenes));

        scenes.request(Worlds.OVERWORLD);
        taskmaster.start(scenes);
    }
}
