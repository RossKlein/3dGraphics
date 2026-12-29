package Ross.Modules.world.terrain.surface;

import Ross.Modules.Check;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.RegionGenerator;

import java.util.HashMap;
import java.util.Map;

/**
 * The promises of the ground: tiles of one level meet without gaps, coarse levels keep the height of fine ones, and a
 * cliff rises from its line and no further out. A tableland at the coast has a flat top and drops to the sea in one wall.
 */
public final class SurfaceTest {

    private static final long SEED = 7;
    private static final int  SIZE = 64;
    /** Metres of a tableland high enough for a tall cliff. */
    private static final double TABLE = 125;

    public static void main(String[] args) {
        Check.run("tiles of one spacing agree across a region border, and coarse ones keep the average height", 60_000, SurfaceTest::tilesMeet);
        Check.run("a cliff leaves the ground in front of its foot alone", () -> hardFoot(1, 0));
        Check.run("so does the tall cliff of a tableland, alone and where a coastal cliff meets it", () -> {
            hardFoot(0, TABLE);
            hardFoot(1, TABLE);
        });
        Check.run("a tableland is flat behind its rim and falls to the shore in one steep wall", SurfaceTest::tableland);
        Check.finish();
    }

    private static void tilesMeet() {
        RegionGenerator generator = new TerrainPipeline(SEED).regions;
        Map<RegionCoord, Region> regions = new HashMap<>();
        for (int x = 0; x < 2; x++) {
            for (int z = -1; z < 2; z++) {
                RegionCoord coord = new RegionCoord(x, z);
                regions.put(coord, generator.generate(coord, () -> false));
            }
        }
        Surface surface = new TerrainPipeline(SEED).surface;
        double border = RegionCoord.CELLS * (double) RegionCoord.CELL_SIZE;

        int rocky = 0;
        double fine = 0, coarse = 0;
        int squares = 0;
        for (double z = 0; z < border; z += SIZE) {
            Tile tile = new Tile(surface, regions, border - 32, z, 1);
            for (int colour : tile.colours) if (colour >>> 24 > 0) rocky++;
            tile.mustAgreeWith(new Tile(surface, regions, border - 5, z - 23, 1));
            // A square along the border that one tile of 8 m covers, and so do 64 tiles of 1 m
            if (z % (8 * SIZE) == 0) {
                Tile wide = new Tile(surface, regions, border - 128, z, 4);
                wide.mustAgreeWith(new Tile(surface, regions, border - 100, z - 92, 4));

                coarse += new Tile(surface, regions, border - 4 * SIZE, z, 8).average();
                for (int i = 0; i < 64; i++) {
                    double east = border - 4 * SIZE + i % 8 * SIZE, south = z + i / 8 * SIZE;
                    fine += new Tile(surface, regions, east, south, 1).average() / 64;
                }
                squares++;
            }
        }
        if (rocky < 1000) throw new AssertionError("hardly any cliff tested: " + rocky + " points");
        double difference = (coarse - fine) / squares;
        if (Math.abs(difference) > 1) throw new AssertionError("8 m tiles are off by " + difference + " m on average");
    }

    private static final class Tile {
        final double x, z, spacing;
        final float[] heights = new float[SIZE * SIZE];
        final int[]   colours = new int[SIZE * SIZE];

        Tile(Surface surface, Map<RegionCoord, Region> regions, double x, double z, double spacing) {
            this.x = x;
            this.z = z;
            this.spacing = spacing;
            surface.fill(x, z, spacing, SIZE, regions::get, heights, colours);
        }

        double average() {
            double sum = 0;
            for (float height : heights) sum += height;
            return sum / heights.length;
        }

        void mustAgreeWith(Tile other) {
            for (int i = 0; i < heights.length; i++) {
                double wx = other.x + i % SIZE * other.spacing, wz = other.z + i / SIZE * other.spacing;
                int column = (int) ((wx - x) / spacing), row = (int) ((wz - z) / spacing);
                if (wx < x || wz < z || column >= SIZE || row >= SIZE) continue;
                int here = row * SIZE + column;
                if (heights[here] != other.heights[i] || colours[here] != other.colours[i]) {
                    throw new AssertionError("differs at " + wx + ", " + wz);
                }
            }
        }
    }

    /** Walks inland over a straight coast with a cliff of a strength and a tableland of a height, many times. */
    private static void hardFoot(double strength, double table) {
        CliffLayer cliff = new CliffLayer(new HashNoise(SEED), new RockNoise(SEED));
        CliffLayer.Shape p = new CliffLayer.Shape();
        Detail fine = new Detail(1);
        int feet = 0;
        double climbed = 0;
        for (double z = 0; z < 20_000; z += 50) {
            boolean front = false;
            for (double shore = -60; shore < 250; shore++) {
                cliff.shape(shore, z, shore, strength, table, fine, p);
                if (p.front && p.rise != 0) throw new AssertionError("raised in front of the foot at " + shore + ", " + z);
                if (front && !p.front) {
                    feet++;
                    // The foot is rounded, so the height is looked for a little way up the bank
                    cliff.shape(shore + 12, z, shore + 12, strength, table, fine, p);
                    climbed += p.rise;
                }
                front = p.front;
            }
        }
        if (feet < 300 || climbed / feet < 5) {
            throw new AssertionError("no bank behind the foot: " + feet + " feet, " + climbed / feet + " m up after 12 m");
        }
    }

    /** Walks from the water far onto a tableland behind a straight coast, many times. */
    private static void tableland() {
        CliffLayer cliff = new CliffLayer(new HashNoise(SEED), new RockNoise(SEED));
        CliffLayer.Shape p = new CliffLayer.Shape();
        Detail fine = new Detail(1);
        int walks = 0;
        double wall = 0;
        for (double z = 0; z < 20_000; z += 50) {
            double last = 0;
            int steep = 0;
            for (double shore = -69; shore < 600; shore++) {
                cliff.shape(shore, z, shore, 0, TABLE, fine, p);
                double step = p.rise - last;
                last = p.rise;
                // Beyond the reach of the rim there is nothing but the tableland, up to where it is no longer looked for and on
                if (shore > 220 && Math.abs(p.rise - TABLE) > 1e-6) {
                    throw new AssertionError("not flat at " + shore + ", " + z + ": " + p.rise + " m");
                }
                if (step > 2) steep++;
                if (step > 12) throw new AssertionError("a step of " + step + " m at " + shore + ", " + z);
            }
            walks++;
            wall += steep;
        }
        // Some 25 m of the way at 80 degrees and rounded at both ends, more where the wall is crossed at an angle
        if (wall / walks < 12 || wall / walks > 60) throw new AssertionError("the wall is " + wall / walks + " m deep");
    }
}
