package Ross.Modules.world.tiles;

/**
 * Finished ground for one {@link TileKey}. Never changed once it is in a {@link TerrainStore}, so any thread may read
 * it. Arrays are indexed {@code row * TileKey.SAMPLES + column}.
 *
 * @param heights metres above sea level
 * @param colours as {@link Ross.Modules.world.surface.Surface#fill} writes them
 */
public record TerrainTile(TileKey key, float[] heights, int[] colours) { }
