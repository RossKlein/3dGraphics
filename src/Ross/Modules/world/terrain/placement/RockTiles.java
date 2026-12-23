package Ross.Modules.world.terrain.placement;

/** Where finished squares of rocks can be looked up. Safe from any thread and never waits. */
public interface RockTiles {

    /** The square's rocks, or null if they are not ready. */
    RockTile rocks(RockKey key);
}
