package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Curves;
import Ross.Modules.world.terrain.region.Biome;

/** The colours of the soil, as 0xRRGGBB. Rock is painted over them by the terrain shader. */
final class Palette {

    static final int SAND          = 0xE9D6A0;
    static final int WET_SAND      = 0xE4D3A2;
    /** Stronger than it looks in the game: the water over it takes out most of the red. */
    static final int CORAL         = 0xE97A60;
    static final int ROCKY_BEACH   = 0x9A9EA0;
    private static final int SHINGLE_DRY  = 0xACABA3;
    private static final int SHINGLE_DAMP = 0x8A8F94;
    /** The climate's dampness up to which stone is the dry kind, and from which it is slate; as in rock.glsl. */
    private static final double DRY_UP_TO = 0.35, DAMP_FROM = 0.6;
    static final int COAST_GRASS   = 0x7DA650;
    static final int DRY_SCRUB     = 0xA98F56;
    static final int GRASSLAND     = 0x6F9A48;
    static final int CLEARING      = 0x8DB058;
    static final int LIGHT_CANOPY  = 0x3F7A3A;
    static final int DENSE_JUNGLE  = 0x1F5230;
    static final int SWAMP_FOREST  = 0x4A5428;
    static final int CLOUD_FOREST  = 0x3B6B55;

    private Palette() { }

    /** {@link #ROCKY_BEACH} stands for this until the climate is known: pale where dry, slate grey where damp. */
    static int shingle(double damp) {
        double t = Curves.smoothstep(DRY_UP_TO, DAMP_FROM, damp);
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int dry = SHINGLE_DRY >> shift & 0xFF, slate = SHINGLE_DAMP >> shift & 0xFF;
            out |= (int) Math.round(dry + (slate - dry) * t) << shift;
        }
        return out;
    }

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
