package Ross.Instance.features.terrain;

import Ross.Modules.Check;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.HashMap;
import java.util.Map;

public final class StandInTest {

    private static final int SIZE = TileKey.SAMPLES;

    public static void main(String[] args) {
        Check.run("a slope stays a slope, also across the edges of tiles", 10_000, () -> {
            Map<TileKey, TerrainTile> ready = new HashMap<>();
            for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) ready.put(new TileKey(3, x, z), slope(new TileKey(3, x, z)));
            for (int level = 0; level < 3; level++) {
                // all that lie in the tile just below zero, where rounding could go the wrong way
                int across = 1 << 3 - level;
                for (int z = -across; z < 0; z++) for (int x = -across; x < 0; x++) follows(new TileKey(level, x, z), ready, 0);
            }
        });
        Check.run("beside a missing tile it goes on level, and no further off than one coarse cell", 10_000, () -> {
            Map<TileKey, TerrainTile> ready = new HashMap<>();
            ready.put(new TileKey(3, 0, 0), slope(new TileKey(3, 0, 0)));
            for (int z = 0; z < 8; z++) for (int x = 0; x < 8; x++) follows(new TileKey(0, x, z), ready, 8 * (.5 + .25));
        });
        Check.finish();
    }

    private static double height(double x, double z) { return 20 + .5 * x - .25 * z; }

    private static TerrainTile slope(TileKey key) {
        int points = SIZE * SIZE;
        float[] heights = new float[points];
        for (int i = 0; i < points; i++) {
            heights[i] = (float) height((key.firstStepX() + i % SIZE) * (double) key.spacing(), (key.firstStepZ() + i / SIZE) * (double) key.spacing());
        }
        return new TerrainTile(key, heights, new int[points], new byte[points], new short[points], new byte[points], null, null);
    }

    private static void follows(TileKey key, Map<TileKey, TerrainTile> ready, double off) {
        int coarser = 3 - key.level(), x0 = key.firstStepX(), z0 = key.firstStepZ();
        TerrainTile made = StandIn.of(key, ready.get(new TileKey(3, key.x() >> coarser, key.z() >> coarser)), ready::get, x0, z0, x0 + SIZE, z0 + SIZE);
        for (int i = 0; i < SIZE * SIZE; i++) {
            double wanted = height((x0 + i % SIZE) * (double) key.spacing(), (z0 + i / SIZE) * (double) key.spacing());
            if (Math.abs(made.heights()[i] - wanted) > off + 1e-3) throw new AssertionError(key + " point " + i + ": " + made.heights()[i] + " and not " + wanted);
        }
    }
}
