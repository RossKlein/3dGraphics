package Ross.Modules.physics;

import java.util.List;
import java.util.function.Predicate;

/**
 * What can be touched of a feature: the third half beside {@code SceneFeature} and {@code RenderFeature}, and no more bound to how it is
 * drawn than those are to each other. It is divided into pieces, each with a key: any record that says which one and how simple a shape of it.
 * {@link Colliders} asks which are needed, has them made and takes them away again.
 *
 * @param <K> the keys
 */
public interface PhysicsFeature<K> {

    Group group();

    /**
     * The pieces there have to be, the most urgent first. No two may stand for the same thing. What cannot be made yet is left out.
     * Update thread; called up to a hundred times a second.
     *
     * @param made which there are, so that one need not give way to another as soon as the thing that moves goes a step back
     */
    List<K> near(Reach reach, Predicate<K> made);

    /** Metres from a reach to a piece, 0 if they touch. Update thread. */
    double away(Reach reach, K piece);

    /** Whether two pieces stand for the same thing, or parts of it. Update thread. */
    boolean same(K one, K other);

    /** Makes a piece, or gives null if that is not possible any more. On a worker. */
    Collider make(K piece);

    /**
     * Metres above the sea below which nothing can be at a place, whether there are colliders or not, or NaN if that is not known.
     * Update thread.
     */
    default double floor(double x, double z) { return Double.NaN; }

    /** Frees what its colliders shared. The last call. */
    default void close() { }
}
