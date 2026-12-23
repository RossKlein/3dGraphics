package Ross.Instance;

import Ross.Modules.JobModule;
import Ross.Modules.config.EngineConfig;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.UserSettings;
import Ross.Modules.scene.LayerManager;
import Ross.Modules.view.FreeFly;
import Ross.Modules.view.WorldView;

public class Main {

    public static void main(String[] args) {
        SceneConfig  scene      = SceneConfig.OVERWORLD;
        UserSettings settings   = UserSettings.DEFAULT;
        JobModule    taskmaster = new JobModule(EngineConfig.DEFAULT, settings);
        WorldView    view       = new WorldView(scene, settings,
                new FreeFly(scene.flySpeed(), settings.mouseSensitivity()));
        LayerManager lm         = new LayerManager(view);

        // Scene: sky background + terrain + UI overlays
        //
        // WORLD layers (render into offscreen FBO → post-process → screen):
        //   SkyLayer         order 0   procedural sky gradient + sun disc + halo
        //   TerrainLayer     order 1   streaming terrain
        //
        // Post-process (added by SkyLayer on first render):
        //   GodRaysPass              64-sample radial blur toward the sun
        //
        // SCREEN layers (drawn on top of the post-processed image):
        //   ControlsHudLayer order 0  RmlUi key reference + live FOV/position
        //   DebugLayer       order 99 flamegraph profiler overlay
        //
        // Controls:
        //   W/A/S/D        move         Q/E          up/down
        //   Mouse drag     rotate       Ctrl+drag    view held still
        //   Scroll         FOV zoom
        //   Esc            toggle pause menu
        //   Enter          capture flamegraph
        //   Backspace      reset flamegraph
        //
        // Font setup (required for ControlsHudLayer text):
        //   Place Roboto-Regular.ttf in res/ui/fonts/  (see README.txt there)
        //   Build the native lib: cd native && ./build.sh

        lm.push(new SkyLayer(lm),                    taskmaster);  // WORLD order 0 — sky gradient + sun
        lm.push(new TerrainLayer(scene),             taskmaster);  // WORLD order 1 — streaming terrain
        lm.push(new ControlsHudLayer(view.clock()),  taskmaster);  // SCREEN order 0 — key reference HUD
        lm.push(new DebugLayer(),                    taskmaster);  // SCREEN order 99 — flamegraph

        taskmaster.start(lm);
    }
}
