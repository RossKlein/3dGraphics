package Ross.Instance.overlay;

import Ross.Instance.Worlds;
import Ross.Modules.Job;
import Ross.Modules.scene.SceneDefinition;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.scene.SceneManager;
import Ross.Modules.view.Tick;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * The keys that change world, and the list of the worlds a player can choose from.
 */
public class WorldKeys implements SceneFeature {

    /**
     * One choice of world as the player sees it.
     *
     * @param key     GLFW code of the key that loads it
     * @param keyName what is printed on that key
     * @param id      the {@link SceneDefinition#name} of the world this entry stands for, or an id of its own if the
     *                entry makes a new one
     * @param title   the choice's name on screen
     * @param orbits  whether the camera circles a point instead of flying, which changes what the controls do
     * @param world   the recipe to load when it is chosen
     */
    public record Entry(int key, String keyName, String id, String title, boolean orbits,
                        Supplier<SceneDefinition> world) { }

    /** Every choice, in the order the HUD and the pause menu list them. */
    public static final List<Entry> WORLDS = List.of(
            new Entry(GLFW.GLFW_KEY_F1, "F1", "overworld", "Overworld",    false, () -> Worlds.OVERWORLD),
            new Entry(GLFW.GLFW_KEY_F2, "F2", "teapot",    "Teapot",       true,  () -> Worlds.TEAPOT),
            new Entry(GLFW.GLFW_KEY_F3, "F3", "gallery",   "Rock gallery", false, () -> Worlds.GALLERY),
            new Entry(GLFW.GLFW_KEY_F4, "F4", "new",       "New world",    false, WorldKeys::newWorld),
            new Entry(GLFW.GLFW_KEY_F5, "F5", "stones",    "Stone gallery", false, () -> Worlds.STONES),
            new Entry(GLFW.GLFW_KEY_F7, "F7", "trees",     "Tree gallery", false, () -> Worlds.TREES),
            new Entry(GLFW.GLFW_KEY_F8, "F8", "forest",    "Test forest",  false, () -> Worlds.FOREST),
            new Entry(GLFW.GLFW_KEY_F11, "F11", "grasses", "Grass gallery", false, () -> Worlds.GRASSES),
            new Entry(GLFW.GLFW_KEY_F10, "F10", "accents", "Shrub gallery", false, () -> Worlds.ACCENTS));

    /** An overworld that has not been seen before. Its seed is printed, so that it can be found again. */
    private static SceneDefinition newWorld() {
        // 32 bits: plenty of worlds, and short enough to write down.
        long seed = ThreadLocalRandom.current().nextInt() & 0xFFFFFFFFL;
        System.out.println("[World] New world, seed=" + Long.toHexString(seed));
        return Worlds.overworld(seed);
    }

    /** The entry with this {@link Entry#id}, or null if there is none. */
    static Entry entry(String id) {
        for (Entry entry : WORLDS) {
            if (entry.id().equals(id)) return entry;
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
            if (down && !wasDown[i]) scenes.request(WORLDS.get(i).world().get());
            wasDown[i] = down;
        }
        return List.of();
    }
}
