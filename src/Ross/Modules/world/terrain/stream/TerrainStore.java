package Ross.Modules.world.terrain.stream;

import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.scatter.Squares;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The finished regions, tiles and squares of strewn things, such as rocks, of one world. Jobs add to it, the {@link TerrainStreamer} removes what is no
 * longer needed, and the GL thread reads tiles and squares from it. All methods are safe from any thread and never wait.
 */
public final class TerrainStore implements Regions, Squares {

    final Map<RegionCoord, Region>  regions = new ConcurrentHashMap<>();
    final Map<TileKey, TerrainTile> tiles   = new ConcurrentHashMap<>();
    final Map<SquareKey, Square>    squares = new ConcurrentHashMap<>();

    /** The tile, or null if it is not ready. */
    public TerrainTile tile(TileKey key) { return tiles.get(key); }

    @Override public Square square(SquareKey key) { return squares.get(key); }

    /** The region, or null if it is not ready. */
    @Override public Region at(RegionCoord coord) { return regions.get(coord); }
}
