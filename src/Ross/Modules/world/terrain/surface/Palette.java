package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.region.Biome;

/** The colours of the soil, as 0xRRGGBB. Rock is painted over them by the terrain shader. */
final class Palette {

    static final int SAND          = 0xE9D6A0;
    static final int WET_SAND      = 0xE4D3A2;
    /** Stronger than it looks in the game: the water over it takes out most of the red. */
    static final int CORAL         = 0xE97A60;
    static final int ROCKY_BEACH   = 0xA99C86;
    static final int COAST_GRASS   = 0x7DA650;
    static final int DRY_SCRUB     = 0xA98F56;
    static final int GRASSLAND     = 0x6F9A48;
    static final int CLEARING      = 0x8DB058;
    static final int LIGHT_CANOPY  = 0x3F7A3A;
    static final int DENSE_JUNGLE  = 0x1F5230;
    static final int SWAMP_FOREST  = 0x4A5428;
    static final int CLOUD_FOREST  = 0x3B6B55;

    private Palette() { }

    static int of(Biome biome) {
        return switch (biome) {
            case WATER         -> WET_SAND;
            case SAND          -> SAND;
            case ROCKY_BEACH   -> ROCKY_BEACH;
            case COAST_GRASS   -> COAST_GRASS;
            case DRY_SCRUB     -> DRY_SCRUB;
            case GRASSLAND     -> GRASSLAND;
            case CLEARING      -> CLEARING;
            case LIGHT_CANOPY  -> LIGHT_CANOPY;
            case DENSE_JUNGLE  -> DENSE_JUNGLE;
            case SWAMP_FOREST  -> SWAMP_FOREST;
            case CLOUD_FOREST  -> CLOUD_FOREST;
        };
    }
}
