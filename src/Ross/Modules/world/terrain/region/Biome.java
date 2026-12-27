package Ross.Modules.world.terrain.region;

/** What the ground is. The ordinal is what a {@link Region} stores. */
public enum Biome {
    WATER("Water"), SAND("Sandy beach"), ROCKY_BEACH("Rocky beach"), COAST_GRASS("Coast grass"), DRY_SCRUB("Dry scrub"),
    GRASSLAND("Grassland"), CLEARING("Clearing"), LIGHT_CANOPY("Light canopy"), DENSE_JUNGLE("Dense jungle"),
    SWAMP_FOREST("Swamp forest"), CLOUD_FOREST("Cloud forest");

    /** What it is called on screen. */
    public final String title;

    Biome(String title) { this.title = title; }

    private static final Biome[] ALL = values();

    public static Biome of(int ordinal) { return ALL[ordinal]; }

    /** Forest of any kind, including clearings in it. */
    public boolean isJungle() { return ordinal() >= CLEARING.ordinal(); }
}
