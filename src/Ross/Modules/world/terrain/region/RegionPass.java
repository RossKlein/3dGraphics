package Ross.Modules.world.terrain.region;

/**
 * One step of working out <em>what</em> the terrain is, for a whole region at once. A pass may look at the cells
 * around a cell, which is the reason to write one instead of a surface layer. It reads what earlier passes left in the
 * work area and adds its own.
 *
 * <p>Holds no state, because many threads use the same pass.
 */
public interface RegionPass {
    void run(RegionWork work, LandRules rules);
}
