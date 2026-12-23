package Ross.Instance.overlay;

import Ross.Instance.Worlds;
import Ross.Modules.Job;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.scene.SceneManager;
import Ross.Modules.view.Tick;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * The keys that change world: F1 for the overworld, F2 for the teapot world.
 */
public class WorldKeys implements SceneFeature {

    private final SceneManager scenes;

    private boolean f1WasDown = false;
    private boolean f2WasDown = false;

    public WorldKeys(SceneManager scenes) {
        this.scenes = scenes;
    }

    @Override
    public List<Job> update(Tick tick) {
        // On the press only: a request every tick while held would keep restarting the load.
        boolean f1Down = tick.input().isKeyDown(GLFW.GLFW_KEY_F1);
        boolean f2Down = tick.input().isKeyDown(GLFW.GLFW_KEY_F2);
        if (f1Down && !f1WasDown) scenes.request(Worlds.OVERWORLD);
        if (f2Down && !f2WasDown) scenes.request(Worlds.TEAPOT);
        f1WasDown = f1Down;
        f2WasDown = f2Down;
        return List.of();
    }
}
