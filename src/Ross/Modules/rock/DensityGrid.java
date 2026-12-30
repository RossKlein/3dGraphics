package Ross.Modules.rock;

/**
 * A rock's density sampled on a regular grid, positive being solid.
 *
 * @param density x runs fastest, then y, then z
 * @param cell    metres between grid points
 */
record DensityGrid(float[] density, int nx, int ny, int nz,
                   double originX, double originY, double originZ, double cell) { }
