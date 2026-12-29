package Ross.Modules.world.terrain.region;

import Ross.Modules.Check;
import Ross.Modules.world.terrain.TerrainPipeline;

/** What an endless world depends on: regions computed separately must fit together. */
public final class RegionTest {

    private static final int N = RegionCoord.CELLS;

    public static void main(String[] args) {
        Check.run("overlapping regions agree on every cell", 60_000, RegionTest::overlap);
        Check.run("cloud forest never touches swamp forest", 60_000, RegionTest::forests);
        Check.finish();
    }

    private static void overlap() {
        RegionGenerator generator = new TerrainPipeline(7).regions;
        // Shifts chosen so that almost any cell is deep inside one region and near the edge of another.
        int[][] shifts = {{N - 40, 0}, {0, N - 40}, {-37, 211}};
        int farCell = 1_000_000 / RegionCoord.CELL_SIZE;
        for (int start : new int[]{-300, farCell}) {
            Region a = generator.generate(start, -start, () -> false);
            for (int[] shift : shifts) {
                Region b = generator.generate(start + shift[0], -start + shift[1], () -> false);
                compare(a, b, shift[0], shift[1]);
            }
        }
    }

    private static void compare(Region a, Region b, int dx, int dz) {
        for (int z = Math.max(0, dz); z < Math.min(N, N + dz); z++) {
            for (int x = Math.max(0, dx); x < Math.min(N, N + dx); x++) {
                int bx = x - dx, bz = z - dz;
                boolean same = a.biome(x, z) == b.biome(bx, bz)
                        && a.flags(x, z) == b.flags(bx, bz)
                        && a.cliffStrength(x, z) == b.cliffStrength(bx, bz)
                        && a.coastCliff(x, z) == b.coastCliff(bx, bz)
                        && a.backed(x, z) == b.backed(bx, bz)
                        && a.humidity(x, z) == b.humidity(bx, bz)
                        && a.wetness(x, z) == b.wetness(bx, bz)
                        && a.height(x, z) == b.height(bx, bz)
                        && a.depth(x, z) == b.depth(bx, bz)
                        && a.shoreDistance(x, z) == b.shoreDistance(bx, bz);
                if (!same) {
                    throw new AssertionError("cell " + (a.firstCellX + x) + ", " + (a.firstCellZ + z)
                            + " differs for a shift of " + dx + ", " + dz);
                }
            }
        }
    }

    private static void forests() {
        RegionGenerator generator = new TerrainPipeline(7).regions;
        int cloud = 0, swamp = 0;
        for (int rx = 0; rx < 3; rx++) {
            for (int rz = 0; rz < 3; rz++) {
                Region region = generator.generate(new RegionCoord(rx, rz), () -> false);
                for (int z = 0; z < N; z++) {
                    for (int x = 0; x < N; x++) {
                        Biome biome = region.biome(x, z);
                        if (biome == Biome.SWAMP_FOREST) swamp++;
                        if (biome != Biome.CLOUD_FOREST) continue;
                        cloud++;
                        for (int nz = Math.max(0, z - 1); nz <= Math.min(N - 1, z + 1); nz++) {
                            for (int nx = Math.max(0, x - 1); nx <= Math.min(N - 1, x + 1); nx++) {
                                if (region.biome(nx, nz) == Biome.SWAMP_FOREST) {
                                    throw new AssertionError("touching at " + x + ", " + z + " of region " + rx + ", " + rz);
                                }
                            }
                        }
                    }
                }
            }
        }
        if (cloud == 0 || swamp == 0) throw new AssertionError("nothing tested: " + cloud + " and " + swamp + " cells");
    }
}
