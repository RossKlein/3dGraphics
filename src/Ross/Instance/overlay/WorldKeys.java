package Ross.Instance.overlay;

import Ross.Instance.Worlds;
import Ross.Modules.Job;
import Ross.Modules.scene.SceneDefinition;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.scene.SceneManager;
import Ross.Modules.view.Tick;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * The keys that change world: F1 for the overworld, F2 for the teapot world, F3 for the rock gallery.
 */
public class WorldKeys implements SceneFeature {

    private record WorldKey(int key, SceneDefinition world) { }

    private final List<WorldKey> keys = List.of(
            new WorldKey(GLFW.GLFW_KEY_F1, Worlds.OVERWORLD),
            new WorldKey(GLFW.GLFW_KEY_F2, Worlds.TEAPOT),
            new WorldKey(GLFW.GLFW_KEY_F3, Worlds.GALLERY));

    private final SceneManager scenes;
    private final boolean[]    wasDown = new boolean[keys.size()];

    public WorldKeys(SceneManager scenes) {
        this.scenes = scenes;
    }

    @Override
    public List<Job> update(Tick tick) {
        for (int i = 0; i < wasDown.length; i++) {
            boolean down = tick.input().isKeyDown(keys.get(i).key());
            // On the press only: a request every tick while held would keep restarting the load.
            if (down && !wasDown[i]) scenes.request(keys.get(i).world());
            wasDown[i] = down;
        }
        return List.of();
    }
}
