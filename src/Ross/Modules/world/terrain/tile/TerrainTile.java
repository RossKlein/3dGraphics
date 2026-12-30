package Ross.Modules.world.terrain.tile;

/**
 * Finished ground for one {@link TileKey}. Never changed once it is in a {@link Ross.Modules.world.terrain.stream.TerrainStore}, so any thread may read
 * it. Arrays are indexed {@code row * TileKey.SAMPLES + column}.
 *
 * @param heights metres above sea level
 * @param colours as {@link Ross.Modules.world.terrain.surface.Surface#fill} writes them
 * @param damp    likewise
 * @param shore   likewise
 * @param lush    likewise
 * @param water   likewise, or null if there is no stream or pond
 * @param swell   likewise, or null if no coast is near
 */
public record TerrainTile(TileKey key, float[] heights, int[] colours, byte[] damp, short[] shore, byte[] lush, float[] water, float[] swell) { }
