package Ross.Instance;

import Ross.Modules.JobModule;
import Ross.Modules.config.EngineConfig;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.UserSettings;
import Ross.Modules.scene.GameState;
import Ross.Modules.scene.LayerManager;

public class Main {

    public static void main(String[] args) {
        SceneConfig  scene      = SceneConfig.OVERWORLD;
        JobModule    taskmaster = new JobModule(EngineConfig.DEFAULT, UserSettings.DEFAULT);
        GameState    state      = new GameState(scene);
        LayerManager lm         = new LayerManager(scene, state);

        // Scene: sky background + terrain + UI overlays
        //
        // WORLD layers (render into offscreen FBO → post-process → screen):
        //   SkyLayer         order 0   procedural sky gradient + sun disc + halo
        //   TerrainLayer     order 1   streaming terrain, WASD/mouse camera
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
        //   Mouse drag     rotate       Ctrl+drag    slow rotate
        //   Scroll         FOV zoom
        //   Esc            toggle pause menu
        //   Enter          capture flamegraph
        //   Backspace      reset flamegraph
        //
        // Font setup (required for ControlsHudLayer text):
        //   Place Roboto-Regular.ttf in res/ui/fonts/  (see README.txt there)
        //   Build the native lib: cd native && ./build.sh

        lm.push(new SkyLayer(state, lm),             taskmaster);  // WORLD order 0 — sky gradient + sun
        lm.push(new TerrainLayer(scene, state),      taskmaster);  // WORLD order 1 — streaming terrain
        lm.push(new ControlsHudLayer(state),         taskmaster);  // SCREEN order 0 — key reference HUD
        lm.push(new DebugLayer(),                    taskmaster);  // SCREEN order 99 — flamegraph

        taskmaster.start(lm);
    }
}
