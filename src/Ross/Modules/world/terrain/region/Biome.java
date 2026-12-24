package Ross.Modules.world.terrain.region;

/** What the ground is. The ordinal is what a {@link Region} stores. */
public enum Biome {
    WATER, SAND, ROCKY_BEACH, COAST_GRASS, DRY_SCRUB, GRASSLAND, CLEARING, LIGHT_CANOPY, DENSE_JUNGLE, SWAMP_FOREST, CLOUD_FOREST;

    private static final Biome[] ALL = values();

    public static Biome of(int ordinal) { return ALL[ordinal]; }

    /** Forest of any kind, including clearings in it. */
    public boolean isJungle() { return ordinal() >= CLEARING.ordinal(); }
}
