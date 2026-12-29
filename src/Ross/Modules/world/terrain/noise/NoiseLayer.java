package Ross.Modules.world.terrain.noise;

/**
 * Every independent layer of noise the terrain rules use, with the size of its features in metres.
 *
 * <p>The ordinal seeds the layer, so reordering or inserting changes every world. Add new layers at the end.
 */
public enum NoiseLayer {
    // Coastline
    CONTINENT(7500), BAYS(2400), HEADLANDS(700), COAST_EDGE(180),
    // Shared
    HUMIDITY(4000), ROCK(1300), FINE(140),
    // Coast and beaches
    COAST_WIDTH(1300), BEACH_WIDTH(1500), BEACH_EDGE(180), GREEN_COAST(1600), ROCKY_BEACH(420),
    // Cliffs
    CLIFF_START(3200), CLIFF_START_EDGE(700), CLIFF_TYPE(1000),
    // Inland
    WETNESS(1100), MOUNTAIN(4200), MOUNTAIN_EDGE(500), HILLS(3300), BASIN_EDGE(800), JUNGLE(1700), CLEARING(700),
    // Water depth and coral
    SHELF(1100), DROP(1500), DEEP(2200), CORAL(1700), CORAL_PATCH(110), SHELF_DEPTH(900), SEA_BED(260),
    // Mountains cut off at the coast
    TABLELAND(1600);

    /** Features are about this many metres across. */
    public final double size;

    NoiseLayer(double size) {
        this.size = size;
    }
}
