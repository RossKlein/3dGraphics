package Ross.Instance.features.terrain;

import Ross.Modules.world.terrain.surface.Surface;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.function.Function;

/**
 * Ground to show where a tile is not ready: that of a coarser one, blended between its points. With the nearest point
 * alone every slope would be a flight of steps, which the sun shows as stripes.
 */
final class StandIn {

    private static final int SIZE = TileKey.SAMPLES;

    /** The coarser tile, the next in x, the next in z and the one across the corner, as its last points are blended with theirs. */
    private final TerrainTile[] tiles;

    // the four points around the one asked for: in which tile, where in it, and how much each counts
    private final TerrainTile[] in    = new TerrainTile[4];
    private final int[]         at    = new int[4];
    private final float[]       share = new float[4];

    private StandIn(TerrainTile coarse, Function<TileKey, TerrainTile> ready) {
        TileKey key = coarse.key();
        tiles = new TerrainTile[] {coarse, ready.apply(new TileKey(key.level(), key.x() + 1, key.z())),
                ready.apply(new TileKey(key.level(), key.x(), key.z() + 1)), ready.apply(new TileKey(key.level(), key.x() + 1, key.z() + 1))};
    }

    /**
     * A tile made up from a coarser one that it lies in. Only the points of a rectangle are filled, given in steps of the
     * finer level with exclusive ends.
     *
     * @param ready gives the tiles there are, or null
     */
    static TerrainTile of(TileKey key, TerrainTile coarse, Function<TileKey, TerrainTile> ready, int x0, int z0, int x1, int z1) {
        StandIn from    = new StandIn(coarse, ready);
        int     coarser = coarse.key().level() - key.level(), points = SIZE * SIZE;
        boolean wet = false, washed = false;
        for (TerrainTile tile : from.tiles) {
            wet    |= tile != null && tile.water() != null;
            washed |= tile != null && tile.swell() != null;
        }
        TerrainTile made = new TerrainTile(key, new float[points], new int[points], new byte[points], new short[points], new byte[points],
                wet ? new float[4 * points] : null, washed ? new float[3 * points] : null);
        for (int z = z0; z < z1; z++) {
            for (int x = x0; x < x1; x++) {
                from.moveTo(x, z, coarser);
                from.blend(made, (z - key.firstStepZ()) * SIZE + x - key.firstStepX());
            }
        }
        return made;
    }

    private void moveTo(int x, int z, int coarser) {
        float cell  = 1 << coarser;
        int   left  = (x >> coarser) - tiles[0].key().firstStepX(), back = (z >> coarser) - tiles[0].key().firstStepZ();
        float right = (x & (1 << coarser) - 1) / cell, front = (z & (1 << coarser) - 1) / cell;
        for (int i = 0; i < 4; i++) {
            int px = left + (i & 1), pz = back + (i >> 1);
            TerrainTile tile = tiles[(px == SIZE ? 1 : 0) + (pz == SIZE ? 2 : 0)];
            // where the next tile is missing too, the ground goes on level from the last point
            in[i]    = tile == null ? tiles[0] : tile;
            at[i]    = tile == null ? Math.min(pz, SIZE - 1) * SIZE + Math.min(px, SIZE - 1) : pz % SIZE * SIZE + px % SIZE;
            share[i] = ((i & 1) == 0 ? 1 - right : right) * (i >> 1 == 0 ? 1 - front : front);
        }
    }

    private void blend(TerrainTile made, int to) {
        float height = 0, rock = 0, damp = 0, shore = 0, lush = 0;
        int   most = 0;
        for (int i = 0; i < 4; i++) {
            TerrainTile tile = in[i];
            int   k = at[i];
            float w = share[i];
            height += w * tile.heights()[k];
            rock   += w * (tile.colours()[k] >>> 24);
            damp   += w * (tile.damp()[k] & 0xFF);
            shore  += w * tile.shore()[k];
            lush   += w * (tile.lush()[k] & 0xFF);
            if (w > share[most]) most = i;
            for (int n = 0; made.water() != null && n < 4; n++) {
                made.water()[4 * to + n] += w * (tile.water() == null ? TerrainRing.DRY[n] : tile.water()[4 * k + n]);
            }
            for (int n = 0; made.swell() != null && n < 3; n++) {
                made.swell()[3 * to + n] += w * (tile.swell() == null ? TerrainRing.NO_SWELL[n] : tile.swell()[3 * k + n]);
            }
        }
        made.heights()[to] = height;
        // the kind of ground and of stone are numbers of things, of which there is nothing in between
        made.colours()[to] = Math.round(rock) << 24 | in[most].colours()[at[most]] & 0xFFFFFF;
        made.damp()[to]    = (byte) Math.round(damp);
        made.shore()[to]   = (short) Math.round(shore);
        made.lush()[to]    = (byte) Math.round(lush);
    }
}
