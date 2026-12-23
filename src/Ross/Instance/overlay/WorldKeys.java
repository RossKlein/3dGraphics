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
 * The keys that change world, and the list of the worlds a player can choose from.
 */
public class WorldKeys implements SceneFeature {

    /**
     * One world as the player sees it.
     *
     * @param key     GLFW code of the key that loads it
     * @param keyName what is printed on that key
     * @param title   the world's name on screen
     * @param orbits  whether the camera circles a point instead of flying, which changes what the controls do
     */
    public record Entry(int key, String keyName, String title, boolean orbits, SceneDefinition world) { }

    /** Every world, in the order the HUD and the pause menu list them. */
    public static final List<Entry> WORLDS = List.of(
            new Entry(GLFW.GLFW_KEY_F1, "F1", "Overworld",    false, Worlds.OVERWORLD),
            new Entry(GLFW.GLFW_KEY_F2, "F2", "Teapot",       true,  Worlds.TEAPOT),
            new Entry(GLFW.GLFW_KEY_F3, "F3", "Rock gallery", false, Worlds.GALLERY));

    /** The entry of the world with this {@link SceneDefinition#name}, or null if it is not listed. */
    static Entry entry(String worldName) {
        for (Entry entry : WORLDS) {
            if (entry.world().name().equals(worldName)) return entry;
        }
        return null;
    }

    /** What to call a world on screen. */
    static String title(String worldName) {
        Entry entry = entry(worldName);
        return entry == null ? worldName : entry.title();
    }

    private final SceneManager scenes;
    private final boolean[]    wasDown = new boolean[WORLDS.size()];

    public WorldKeys(SceneManager scenes) {
        this.scenes = scenes;
    }

    @Override
    public List<Job> update(Tick tick) {
        for (int i = 0; i < wasDown.length; i++) {
            boolean down = tick.input().isKeyDown(WORLDS.get(i).key());
            // On the press only: a request every tick while held would keep restarting the load.
            if (down && !wasDown[i]) scenes.request(WORLDS.get(i).world());
            wasDown[i] = down;
        }
        return List.of();
    }
}
