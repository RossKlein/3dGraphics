package Ross.Modules.world.terrain.surface;

/**
 * One step of working out the exact <em>shape and colour</em> of the ground, for a single point. A layer sees only that
 * point and what the region says there; a rule that has to look around belongs in a region pass. It reads what earlier
 * layers left in the point and changes it.
 *
 * <p>Holds no state between points, because many threads use the same layer. Scratch space goes in the point.
 */
public interface SurfaceLayer {
    void apply(SurfacePoint point);
}
