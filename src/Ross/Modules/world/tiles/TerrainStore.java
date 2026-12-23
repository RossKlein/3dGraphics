package Ross.Modules.world.tiles;

import Ross.Modules.world.region.Region;
import Ross.Modules.world.region.RegionCoord;
import Ross.Modules.world.surface.Surface;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The finished regions and tiles of one world. Jobs add to it, the {@link TerrainStreamer} removes what is no longer
 * needed, and the GL thread reads tiles from it. All methods are safe from any thread and never wait.
 */
public final class TerrainStore implements Surface.Regions {

    final Map<RegionCoord, Region>  regions = new ConcurrentHashMap<>();
    final Map<TileKey, TerrainTile> tiles   = new ConcurrentHashMap<>();

    /** The tile, or null if it is not ready. */
    public TerrainTile tile(TileKey key) { return tiles.get(key); }

    /** The region, or null if it is not ready. */
    @Override public Region at(RegionCoord coord) { return regions.get(coord); }
}
