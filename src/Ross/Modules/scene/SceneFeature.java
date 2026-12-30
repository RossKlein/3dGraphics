package Ross.Modules.scene;

import Ross.Modules.Job;
import Ross.Modules.math.Vec3f;
import Ross.Modules.physics.PhysicsFeature;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.view.Tick;

import java.util.List;

/**
 * One addable piece of a world, such as terrain. This is the half without OpenGL; {@link #renderer()} is the other, and {@link #physics()}
 * a third.
 * All methods are optional. A feature belongs to one {@link Scene} and is never reused.
 */
public interface SceneFeature {

    /** A feature that only draws. */
    static SceneFeature drawing(RenderFeature renderer) {
        return new SceneFeature() {
            @Override public RenderFeature renderer() { return renderer; }
        };
    }

    /** What draws this feature, or null. Returns the same object every time. */
    default RenderFeature renderer() { return null; }

    /** What can be touched of this feature, or null. Asked for once. */
    default PhysicsFeature<?> physics() { return null; }

    /** The sequence that the world can play, or null. Returns the same object every time; one feature of a world at most has any. */
    default Staged staged() { return null; }

    /** Asks for the data the world must have before it is first shown. Called once. */
    default void load(FeatureLoader loader) { }

    /**
     * Called every update tick while the world is active, including paused ticks, on the update thread.
     *
     * @return work of more than about a millisecond, which the tick waits for; do less than that inline
     */
    default List<Job> update(Tick tick) { return List.of(); }

    /** What the land at a place is called, or null if this feature does not know. Called from any thread. */
    default String landAt(Vec3f place) { return null; }
}
