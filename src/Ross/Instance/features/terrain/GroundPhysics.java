package Ross.Instance.features.terrain;

import Ross.Modules.physics.Collider;
import Ross.Modules.physics.Group;
import Ross.Modules.physics.PhysicsFeature;
import Ross.Modules.physics.Reach;
import Ross.Modules.world.terrain.stream.LandBelow;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The ground as something to touch: a collider for each tile that is needed, from the heights that are drawn. It is exact near by, and
 * further off, or when one flies very fast, tiles of coarser levels stand for four finer ones each, and for four of those.
 */
final class GroundPhysics implements PhysicsFeature<TileKey> {

    private static final int SAMPLES = TileKey.SAMPLES, SIDE = SAMPLES + 1;

    /** The coarsest level used, whose tiles are 512 m wide. */
    private static final int COARSEST = 3;
    /** Metres from what moves up to which a tile of each level, from 1, is replaced by the four that are finer. */
    private static final double[] FINER_WITHIN = {0, 64, 128, 256};
    /** So many times as far they stay once they are there. */
    private static final double STAYS = 1.5;
    /** Metres per second from which on the finest level is left out, and the next as well. */
    private static final double FAST = 200, VERY_FAST = 500;
    /** Metres for each metre between points that ground may be above or below what a coarse tile knows of it. */
    private static final double UNSURE = 3;

    /** The lowest and the highest point of a tile. */
    private record Heights(TerrainTile of, float low, float high) { }

    private final Function<TileKey, TerrainTile> tiles;
    private final Map<TileKey, Heights>          heights = new HashMap<>();

    private final LandBelow                      below;

    /** @param tiles finished ones, null for all others; from any thread */
    GroundPhysics(Function<TileKey, TerrainTile> tiles) {
        this.tiles = tiles;
        this.below = new LandBelow(tiles);
    }

    @Override public Group group() { return Group.GROUND; }

    // ---- Which tiles ---------------------------------------------------------

    @Override
    public List<TileKey> near(Reach reach, Predicate<TileKey> made) {
        if (heights.size() > 1000) heights.clear();
        int    finest = reach.speed() < FAST ? 0 : reach.speed() < VERY_FAST ? 1 : 2;
        double wide   = SAMPLES << COARSEST;
        int fromX = tile(Math.min(0, reach.alongX()) + reach.x() - reach.thick(), wide), toX = tile(Math.max(0, reach.alongX()) + reach.x() + reach.thick(), wide);
        int fromZ = tile(Math.min(0, reach.alongZ()) + reach.z() - reach.thick(), wide), toZ = tile(Math.max(0, reach.alongZ()) + reach.z() + reach.thick(), wide);
        List<TileKey> out = new ArrayList<>();
        for (int z = fromZ; z <= toZ; z++) for (int x = fromX; x <= toX; x++) add(out, new TileKey(COARSEST, x, z), reach, finest, made);
        out.sort(Comparator.comparingDouble(key -> reach.near(box(key))));
        return out;
    }

    private static int tile(double metres, double wide) { return (int) Math.floor(metres / wide); }

    private void add(List<TileKey> out, TileKey key, Reach reach, int finest, Predicate<TileKey> made) {
        if (away(reach, key) > 0) return;
        if (key.level() > finest) {
            TileKey[] four = new TileKey[4];
            boolean   all = true, any = false;
            for (int i = 0; i < 4; i++) {
                four[i] = new TileKey(key.level() - 1, 2 * key.x() + i % 2, 2 * key.z() + i / 2);
                if (away(reach, four[i]) <= 0) all &= whole(four[i]);
                any |= made.test(four[i]);
            }
            if (all && reach.near(box(key)) < FINER_WITHIN[key.level()] * (any ? STAYS : 1)) {
                for (TileKey one : four) add(out, one, reach, finest, made);
                return;
            }
        }
        if (whole(key)) out.add(key);
    }

    @Override public double away(Reach reach, TileKey key) { return reach.away(box(key)); }

    @Override
    public boolean same(TileKey one, TileKey other) {
        if (one.level() < other.level()) return same(other, one);
        int finer = one.level() - other.level();
        return other.x() >> finer == one.x() && other.z() >> finer == one.z();
    }

    /** Metres; as high and as deep as can be where the tile is not known. */
    private Reach.Box box(TileKey key) {
        double wide = SAMPLES * (double) key.spacing(), x = key.x() * wide, z = key.z() * wide;
        TerrainTile tile = tiles.apply(key);
        if (tile == null) return new Reach.Box(x, -1e6, z, x + wide, 1e6, z + wide);
        Heights known = heights.get(key);
        if (known == null || known.of != tile) {
            float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
            for (float height : tile.heights()) {
                low  = Math.min(low, height);
                high = Math.max(high, height);
            }
            known = new Heights(tile, low, high);
            heights.put(key, known);
        }
        double unsure = UNSURE * key.spacing();
        return new Reach.Box(x, known.low - unsure, z, x + wide, known.high + unsure, z + wide);
    }

    /** Whether a tile is there, and those that its last row and column are from. */
    private boolean whole(TileKey key) {
        for (int i = 0; i < 4; i++) if (tiles.apply(new TileKey(key.level(), key.x() + i % 2, key.z() + i / 2)) == null) return false;
        return true;
    }

    // ---- Their shape ---------------------------------------------------------

    @Override
    public Collider make(TileKey key) {
        float[][] four = new float[4][];
        for (int i = 0; i < 4; i++) {
            TerrainTile tile = tiles.apply(new TileKey(key.level(), key.x() + i % 2, key.z() + i / 2));
            if (tile == null) return null;
            four[i] = tile.heights();
        }
        float[] all = new float[SIDE * SIDE];
        for (int z = 0; z < SIDE; z++) {
            for (int x = 0; x < SIDE; x++) all[z * SIDE + x] = four[x / SAMPLES + z / SAMPLES * 2][z % SAMPLES * SAMPLES + x % SAMPLES];
        }
        int spacing = key.spacing();
        return Collider.ground(all, SIDE, spacing, (double) key.firstStepX() * spacing, (double) key.firstStepZ() * spacing, key.level());
    }

    /** The drawn ground, from the finest tile there is. */
    @Override public double floor(double x, double z) { return below.at(x, z) ? below.height() : Double.NaN; }
}
