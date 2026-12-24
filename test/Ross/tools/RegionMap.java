package Ross.tools;

import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.region.Biome;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.RegionGenerator;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.IntStream;

/**
 * Draws the generated world from above and prints its averages beside those of the terrain spec, so that a person can
 * judge whether it looks right. Usage: {@code java Ross.tools.RegionMap <seed> <km> <out.png> [centreKmX centreKmZ]}.
 */
public final class RegionMap {

    /** Water colours at these depths in metres, blended in between. */
    private static final double[] WATER_DEPTHS  = {1, 7, 45, 200};
    private static final int[]    WATER_COLOURS = {0x7FE0D8, 0x2FA8C0, 0x1B4A80, 0x0C1C40};

    /** Cells between the centres of the cliff strength dots, and the radius of a dot at full strength. */
    private static final int DOT_SPACING = 10;
    private static final int DOT_RADIUS  = 3;

    private final Region[] regions;
    private final double[] millis;
    /** Index of the first region generated, and how many there are along each axis. */
    private final int regionX, regionZ, across, down;
    /** World cell index of the north-west pixel, and the pixels along one side. */
    private final int firstX, firstZ, size;

    private RegionMap(long seed, int firstX, int firstZ, int size) {
        this.firstX = firstX;
        this.firstZ = firstZ;
        this.size = size;
        regionX = Math.floorDiv(firstX, RegionCoord.CELLS);
        regionZ = Math.floorDiv(firstZ, RegionCoord.CELLS);
        across = Math.floorDiv(firstX + size - 1, RegionCoord.CELLS) - regionX + 1;
        down = Math.floorDiv(firstZ + size - 1, RegionCoord.CELLS) - regionZ + 1;
        regions = new Region[across * down];
        millis = new double[across * down];

        RegionGenerator generator = new TerrainPipeline(seed).regions;
        IntStream.range(0, regions.length).parallel().forEach(i -> {
            RegionCoord coord = new RegionCoord(regionX + i % across, regionZ + i / across);
            long start = System.nanoTime();
            regions[i] = generator.generate(coord, () -> false);
            millis[i] = (System.nanoTime() - start) / 1e6;
        });
    }

    public static void main(String[] args) throws IOException {
        System.setProperty("java.awt.headless", "true");
        if (args.length != 3 && args.length != 5) usage();

        long seed = 0;
        double km = 0, centreX = 0, centreZ = 0;
        try {
            seed = Long.parseLong(args[0]);
            km = Double.parseDouble(args[1]);
            if (args.length == 5) {
                centreX = Double.parseDouble(args[3]);
                centreZ = Double.parseDouble(args[4]);
            }
        } catch (NumberFormatException e) {
            usage();
        }
        int size = (int) Math.round(km * 1000 / RegionCoord.CELL_SIZE);
        if (size < 1) usage();

        int firstX = (int) Math.round((centreX - km / 2) * 1000 / RegionCoord.CELL_SIZE);
        int firstZ = (int) Math.round((centreZ - km / 2) * 1000 / RegionCoord.CELL_SIZE);
        RegionMap map = new RegionMap(seed, firstX, firstZ, size);

        ImageIO.write(map.draw(), "png", new File(args[2]));
        map.printTable();
        System.out.printf(Locale.US, "%d regions generated, mean %.0f ms, worst %.0f ms per region%n",
                map.regions.length, Arrays.stream(map.millis).average().orElse(0),
                Arrays.stream(map.millis).max().orElse(0));
    }

    private static void usage() {
        System.err.println("Usage: java Ross.tools.RegionMap <seed> <km> <out.png> [centreKmX centreKmZ]");
        System.exit(2);
    }

    // ---- cells, by world cell index ------------------------------------------------------------------------------

    /** The region holding a cell, or null beyond the ones generated. */
    private Region region(int x, int z) {
        int rx = Math.floorDiv(x, RegionCoord.CELLS) - regionX;
        int rz = Math.floorDiv(z, RegionCoord.CELLS) - regionZ;
        return rx < 0 || rz < 0 || rx >= across || rz >= down ? null : regions[rz * across + rx];
    }

    private static int local(int cell) { return Math.floorMod(cell, RegionCoord.CELLS); }

    private Biome biome(int x, int z) { return region(x, z).biome(local(x), local(z)); }

    private int flags(int x, int z) { return region(x, z).flags(local(x), local(z)); }

    private boolean isLand(int x, int z) { return region(x, z) != null && biome(x, z) != Biome.WATER; }

    private boolean isWater(int x, int z) { return region(x, z) != null && biome(x, z) == Biome.WATER; }

    private boolean isBeach(int x, int z) {
        return region(x, z) != null && (biome(x, z) == Biome.SAND || biome(x, z) == Biome.ROCKY_BEACH);
    }

    private boolean touchesWater(int x, int z) {
        return isWater(x - 1, z) || isWater(x + 1, z) || isWater(x, z - 1) || isWater(x, z + 1);
    }

    private boolean touchesBeach(int x, int z) {
        return isBeach(x - 1, z) || isBeach(x + 1, z) || isBeach(x, z - 1) || isBeach(x, z + 1);
    }

    private boolean isSeaCliffEdge(int x, int z) {
        return isLand(x, z) && (flags(x, z) & Region.SEA_CLIFF) != 0 && touchesWater(x, z);
    }

    // ---- picture -------------------------------------------------------------------------------------------------

    private BufferedImage draw() {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int pz = 0; pz < size; pz++) {
            for (int px = 0; px < size; px++) image.setRGB(px, pz, colour(firstX + px, firstZ + pz));
        }
        // Lattice anchored to the world, so that maps of different squares put their dots on the same cells.
        for (int pz = Math.floorMod(-firstZ, DOT_SPACING); pz < size; pz += DOT_SPACING) {
            for (int px = Math.floorMod(-firstX, DOT_SPACING); px < size; px += DOT_SPACING) drawDot(image, px, pz);
        }
        return image;
    }

    private int colour(int x, int z) {
        Region r = region(x, z);
        Biome b = biome(x, z);
        if (b == Biome.WATER) {
            return (flags(x, z) & Region.CORAL) != 0 ? 0xF07870 : waterColour(r.depth(local(x), local(z)));
        }
        if (isSeaCliffEdge(x, z)) return 0xA8101C;
        if (isSeaCliffEdge(x - 1, z) || isSeaCliffEdge(x + 1, z) || isSeaCliffEdge(x, z - 1)
                || isSeaCliffEdge(x, z + 1)) {
            return 0xA8101C;
        }
        return switch (b) {
            case CLOUD_FOREST -> 0x4A8080;
            case DENSE_JUNGLE -> 0x12502E;
            case SWAMP_FOREST -> 0x5E5A24;
            case LIGHT_CANOPY -> 0x428A42;
            case CLEARING     -> 0xC6DC78;
            case GRASSLAND    -> 0x82AE56;
            case DRY_SCRUB    -> 0xC49656;
            case COAST_GRASS  -> 0x96C85F;
            case SAND         -> 0xEED898;
            case ROCKY_BEACH  -> 0xB0A48C;
            case WATER        -> throw new AssertionError("water is coloured by depth");
        };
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

    private void drawDot(BufferedImage image, int px, int pz) {
        int x = firstX + px, z = firstZ + pz;
        if (!isLand(x, z)) return;
        float strength = region(x, z).cliffStrength(local(x), local(z));
        if (strength <= 0) return;
        int radius = Math.round(strength * DOT_RADIUS);
        // Coastal cells can hold strength without a cliff flag; they are coastal all the same, hence black.
        int rgb = (flags(x, z) & Region.INLAND_CLIFF) != 0 ? 0xFFFFFF : 0x000000;
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                int ix = px + dx, iz = pz + dz;
                if (dx * dx + dz * dz <= radius * radius && ix >= 0 && iz >= 0 && ix < size && iz < size) {
                    image.setRGB(ix, iz, rgb);
                }
            }
        }
    }

    // ---- averages ------------------------------------------------------------------------------------------------

    private void printTable() {
        long land = 0, inland = 0, jungle = 0, grassland = 0, scrub = 0, cliffed = 0;
        long shoreline = 0, seaCliffs = 0, beachEnds = 0, water = 0, deep = 0;
        double beachReach = 0, deepest = 0, highest = 0;

        for (int z = firstZ; z < firstZ + size; z++) {
            for (int x = firstX; x < firstX + size; x++) {
                Region r = region(x, z);
                int lx = local(x), lz = local(z);
                Biome b = r.biome(lx, lz);
                if (b == Biome.WATER) {
                    water++;
                    if (r.depth(lx, lz) > 45) deep++;
                    continue;
                }
                float shore = r.shoreDistance(lx, lz);
                land++;
                deepest = Math.max(deepest, shore);
                highest = Math.max(highest, r.height(lx, lz));
                if (r.cliffStrength(lx, lz) > 0) cliffed++;
                if (b == Biome.DRY_SCRUB) scrub++;

                boolean coastal = isBeach(x, z) || b == Biome.COAST_GRASS || b == Biome.DRY_SCRUB && shore < 270;
                if (!coastal) {
                    inland++;
                    if (b.isJungle()) jungle++;
                    if (b == Biome.GRASSLAND) grassland++;
                }
                if (touchesWater(x, z)) {
                    shoreline++;
                    if ((r.flags(lx, lz) & Region.SEA_CLIFF) != 0) seaCliffs++;
                }
                // Where a beach turns green; on open coast sand simply runs out inland, which says nothing of its width
                if (b == Biome.COAST_GRASS && touchesBeach(x, z)) {
                    beachEnds++;
                    beachReach += shore;
                }
            }
        }

        System.out.printf("%-36s | %8s | %12s | %s%n", "measure", "this map", "spec average", "spec range");
        percent("Land share", land, (long) size * size, 52, 51, 54);
        percent("Jungle share of inland", jungle, inland, 75, 72, 76);
        percent("Grassland share of inland", grassland, inland, 22, 21, 22);
        percent("Dry scrub share of all land", scrub, land, 7, 5, 9);
        row("Beach depth", "m", beachEnds == 0 ? Double.NaN : beachReach / beachEnds, 106, 101, 110);
        percent("Sea cliffs, share of shoreline", seaCliffs, shoreline, 13, 11, 15);
        percent("Land with any cliff strength", cliffed, land, 20, 16, 22);
        percent("Water deeper than 45 m", deep, water, 45, 39, 51);
        row("Deepest inland point (ours to 2,600)", "m", land == 0 ? Double.NaN : deepest, 2700, 2460, 2960);
        row("Highest rough height", "m", land == 0 ? Double.NaN : highest, 590, 582, 597);
    }

    private static void percent(String name, long part, long whole, int average, int low, int high) {
        row(name, "%", whole == 0 ? Double.NaN : 100.0 * part / whole, average, low, high);
    }

    /** A value of NaN means there were no cells to measure. */
    private static void row(String name, String unit, double value, int average, int low, int high) {
        String shown = Double.isNaN(value) ? "n/a" : String.format(Locale.US, "%,.0f %s", value, unit);
        String mark = Math.round(value) < low || Math.round(value) > high ? " !" : "";
        System.out.printf(Locale.US, "%-36s | %8s | %12s | %,d-%,d %s%s%n",
                name, shown, String.format(Locale.US, "%,d %s", average, unit), low, high, unit, mark);
    }
}
