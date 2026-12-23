package Ross.Modules.world.terrain.surface;

import Ross.Modules.Check;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.RegionGenerator;

import java.util.HashMap;
import java.util.Map;

/** The two promises of the ground: tiles meet without gaps, and a cliff starts at a hard line. */
public final class SurfaceTest {

    private static final long SEED = 7;
    private static final int  SIZE = 64;

    public static void main(String[] args) {
        Check.run("tiles of any position and spacing agree across a region border", 60_000, SurfaceTest::tilesMeet);
        Check.run("a cliff leaves the ground in front of its foot alone", SurfaceTest::hardFoot);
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
        for (double z = 0; z < border; z += SIZE) {
            Tile tile = new Tile(surface, regions, border - 32, z, 1);
            for (int colour : tile.colours) if (colour >>> 24 > 0) rocky++;
            tile.mustAgreeWith(new Tile(surface, regions, border - 5, z - 23, 1));
            tile.mustAgreeWith(new Tile(surface, regions, border - 64, z - 64, 2));
        }
        if (rocky < 1000) throw new AssertionError("hardly any cliff tested: " + rocky + " points");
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

    /** Walks inland over a straight coast with a strong cliff, many times. */
    private static void hardFoot() {
        CliffLayer cliff = new CliffLayer(new HashNoise(SEED), new RockNoise(SEED));
        CliffLayer.Shape p = new CliffLayer.Shape();
        int feet = 0;
        double climbed = 0;
        for (double z = 0; z < 20_000; z += 50) {
            boolean front = false;
            for (double shore = -60; shore < 250; shore++) {
                cliff.shape(shore, z, shore, 1, p);
                if (p.front && p.rise != 0) throw new AssertionError("raised in front of the foot at " + shore + ", " + z);
                if (front && !p.front) {
                    feet++;
                    cliff.shape(shore + 2, z, shore + 2, 1, p);
                    climbed += p.rise;
                }
                front = p.front;
            }
        }
        if (feet < 300 || climbed / feet < 5) {
            throw new AssertionError("no hard foot: " + feet + " feet, " + climbed / feet + " m up after 2 m");
        }
    }
}
