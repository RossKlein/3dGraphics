package Ross.tools;

import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.region.Biome;
import Ross.Modules.world.terrain.region.MapPainter;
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

    // ---- picture -------------------------------------------------------------------------------------------------

    private BufferedImage draw() {
        MapPainter painter = new MapPainter(where -> {
            int rx = where.x() - regionX, rz = where.z() - regionZ;
            return rx < 0 || rz < 0 || rx >= across || rz >= down ? null : regions[rz * across + rx];
        });
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int pz = 0; pz < size; pz++) {
            for (int px = 0; px < size; px++) image.setRGB(px, pz, painter.colour(firstX + px, firstZ + pz));
        }
        return image;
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
        percent("Land with any cliff strength", cliffed, land, 15, 12, 17);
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
