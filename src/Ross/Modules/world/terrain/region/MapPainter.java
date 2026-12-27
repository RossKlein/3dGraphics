package Ross.Modules.world.terrain.region;

/**
 * The colours of a map of the generated world, one pixel to a region cell: biomes, water by its depth, coral, sea cliffs
 * in red, and dots as large as the cliffs are strong, white inland and black on the coast.
 */
public final class MapPainter {

    /** Water colours at these depths in metres, blended in between. */
    private static final double[] WATER_DEPTHS  = {1, 24, 130, 440};
    private static final int[]    WATER_COLOURS = {0x7FE0D8, 0x2FA8C0, 0x1B4A80, 0x0C1C40};

    /** Cells between the centres of the cliff strength dots, and the radius of a dot at full strength. */
    private static final int DOT_SPACING = 10;
    private static final int DOT_RADIUS  = 3;

    private static final int SEA_CLIFF_COLOUR = 0xA8101C;

    /** Streams and ponds, and metres from the edge of one at which a cell still shows it. */
    private static final int    STREAM_COLOUR = 0x3C9CCB;
    private static final double STREAM_WITHIN = 9, RIVER_WITHIN = 4;

    private final Regions regions;

    /** @param regions may lack some: what a missing one would add to the cells along its border is left out */
    public MapPainter(Regions regions) {
        this.regions = regions;
    }

    /** One region as {@code 0xAARRGGBB}, opaque, row by row from the north-west corner. The region must be there. */
    public int[] paint(RegionCoord which) {
        int[] pixels = new int[RegionCoord.CELLS * RegionCoord.CELLS];
        for (int z = 0, i = 0; z < RegionCoord.CELLS; z++) {
            for (int x = 0; x < RegionCoord.CELLS; x++, i++) {
                pixels[i] = 0xFF000000 | colour(which.firstCellX() + x, which.firstCellZ() + z);
            }
        }
        return pixels;
    }

    /** {@code 0xRRGGBB} for a world cell, whose region must be there. */
    public int colour(int x, int z) {
        int dot = dot(x, z);
        if (dot >= 0) return dot;

        Biome b = biome(x, z);
        if (b == Biome.WATER) {
            return (flags(x, z) & Region.CORAL) != 0 ? 0xF07870 : waterColour(region(x, z).depth(local(x), local(z)));
        }
        if (isSeaCliffEdge(x, z) || isSeaCliffEdge(x - 1, z) || isSeaCliffEdge(x + 1, z) || isSeaCliffEdge(x, z - 1)
                || isSeaCliffEdge(x, z + 1)) {
            return SEA_CLIFF_COLOUR;
        }
        double worldX = x * (double) RegionCoord.CELL_SIZE, worldZ = z * (double) RegionCoord.CELL_SIZE;
        if (region(x, z).waters().distance(worldX, worldZ, STREAM_WITHIN) < STREAM_WITHIN
                || region(x, z).rivers().distance(worldX, worldZ, RIVER_WITHIN) < RIVER_WITHIN) return STREAM_COLOUR;
        return switch (b) {
            case CLOUD_FOREST -> 0x4A8080;
            case DENSE_JUNGLE -> 0x12502E;
            case SWAMP_FOREST -> 0x5E5A24;
            case LIGHT_CANOPY -> 0x428A42;
            case CLEARING     -> 0xC6DC78;
            case GRASSLAND    -> 0x82AE56;
            case DRY_SCRUB    -> 0xC49656;
            case COAST_GRASS  -> (flags(x, z) & Region.SEA_CLIFF) != 0 ? 0x96C85F : 0xD9D08E;    // dunes, but on cliffs
            case SAND         -> 0xEED898;
            case ROCKY_BEACH  -> 0xB0A48C;
            case WATER        -> throw new AssertionError("water is coloured by depth");
        };
    }

    /** The colour of the dot that covers a cell, or -1. Dots are too far apart to touch, so only the nearest counts. */
    private int dot(int x, int z) {
        int dx = Math.floorMod(x + DOT_SPACING / 2, DOT_SPACING) - DOT_SPACING / 2;
        int dz = Math.floorMod(z + DOT_SPACING / 2, DOT_SPACING) - DOT_SPACING / 2;
        if (dx * dx + dz * dz > DOT_RADIUS * DOT_RADIUS) return -1;

        int cx = x - dx, cz = z - dz;
        if (!isLand(cx, cz)) return -1;
        float strength = region(cx, cz).cliffStrength(local(cx), local(cz));
        if (strength <= 0) return -1;
        int radius = Math.round(strength * DOT_RADIUS);
        if (dx * dx + dz * dz > radius * radius) return -1;
        // Coastal cells can hold strength without a cliff flag; they are coastal all the same, hence black.
        return (flags(cx, cz) & Region.INLAND_CLIFF) != 0 ? 0xFFFFFF : 0x000000;
    }

    private static int waterColour(double depth) {
        int i = 1;
        while (i < WATER_DEPTHS.length - 1 && depth > WATER_DEPTHS[i]) i++;
        double t = (depth - WATER_DEPTHS[i - 1]) / (WATER_DEPTHS[i] - WATER_DEPTHS[i - 1]);
        t = Math.max(0, Math.min(1, t));
        int rgb = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int from = WATER_COLOURS[i - 1] >> shift & 0xFF;
            int to = WATER_COLOURS[i] >> shift & 0xFF;
            rgb |= (int) Math.round(from + (to - from) * t) << shift;
        }
        return rgb;
    }

    // ---- Cells, by world cell index ---------------------------------------

    private Region region(int x, int z) {
        return regions.at(new RegionCoord(Math.floorDiv(x, RegionCoord.CELLS), Math.floorDiv(z, RegionCoord.CELLS)));
    }

    private static int local(int cell) { return Math.floorMod(cell, RegionCoord.CELLS); }

    private Biome biome(int x, int z) { return region(x, z).biome(local(x), local(z)); }

    private int flags(int x, int z) { return region(x, z).flags(local(x), local(z)); }

    private boolean isLand(int x, int z) { return region(x, z) != null && biome(x, z) != Biome.WATER; }

    private boolean isWater(int x, int z) { return region(x, z) != null && biome(x, z) == Biome.WATER; }

    private boolean isSeaCliffEdge(int x, int z) {
        return isLand(x, z) && (flags(x, z) & Region.SEA_CLIFF) != 0
                && (isWater(x - 1, z) || isWater(x + 1, z) || isWater(x, z - 1) || isWater(x, z + 1));
    }
}
