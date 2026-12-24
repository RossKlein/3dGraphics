package Ross.Modules.world.terrain.stream;

import Ross.Modules.world.terrain.placement.RockKey;
import Ross.Modules.world.terrain.placement.RockTile;
import Ross.Modules.world.terrain.placement.RockTiles;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The finished regions, tiles and rocks of one world. Jobs add to it, the {@link TerrainStreamer} removes what is no
 * longer needed, and the GL thread reads tiles and rocks from it. All methods are safe from any thread and never wait.
 */
public final class TerrainStore implements Regions, RockTiles {

    final Map<RegionCoord, Region>  regions = new ConcurrentHashMap<>();
    final Map<TileKey, TerrainTile> tiles   = new ConcurrentHashMap<>();
    final Map<RockKey, RockTile>    rocks   = new ConcurrentHashMap<>();

    /** The tile, or null if it is not ready. */
    public TerrainTile tile(TileKey key) { return tiles.get(key); }

    @Override public RockTile rocks(RockKey key) { return rocks.get(key); }

    /** The region, or null if it is not ready. */
    @Override public Region at(RegionCoord coord) { return regions.get(coord); }
}
