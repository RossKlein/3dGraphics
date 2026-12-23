package Ross.Modules.rock;

/**
 * A rock's density sampled on a regular grid, positive being solid.
 *
 * @param density x runs fastest, then y, then z
 * @param cell    metres between grid points
 */
record DensityGrid(float[] density, int nx, int ny, int nz,
                   double originX, double originY, double originZ, double cell) {

    /** Whether a point is inside the rock, reading linearly between grid points. Beyond the grid there is nothing. */
    boolean solid(double x, double y, double z) {
        double gx = (x - originX) / cell, gy = (y - originY) / cell, gz = (z - originZ) / cell;
        if (gx < 0 || gy < 0 || gz < 0 || gx >= nx - 1 || gy >= ny - 1 || gz >= nz - 1) return false;
        int i = (int) gx, j = (int) gy, k = (int) gz;
        double fx = gx - i, fy = gy - j, fz = gz - k;

        float[] d = density;
        int o = i + nx * (j + ny * k), up = nx, deeper = nx * ny;
        double low = RockRelief.mix(
                RockRelief.mix(d[o], d[o + 1], fx),
                RockRelief.mix(d[o + up], d[o + up + 1], fx), fy);
        double high = RockRelief.mix(
                RockRelief.mix(d[o + deeper], d[o + deeper + 1], fx),
                RockRelief.mix(d[o + deeper + up], d[o + deeper + up + 1], fx), fy);
        return RockRelief.mix(low, high, fz) > 0;
    }
}
