package Ross.Modules.world.terrain.stream;

import Ross.Modules.world.World;
import Ross.Modules.world.terrain.surface.GroundType;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.function.Function;

/**
 * The ground at single places, cut into triangles as it is drawn, from the finest tile there is. What the shaders have from
 * {@code common/ground.glsl}. For one thread at a time, and quick for places close to each other.
 */
public final class LandBelow {

    private static final int          SAMPLES = TileKey.SAMPLES;
    private static final GroundType[] TYPES   = GroundType.values();

    private final Function<TileKey, TerrainTile> tiles;
    /** The four tiles last asked for, of each level, null where there is none; and which they are. */
    private final TerrainTile[][] known = new TerrainTile[World.LOD_COUNT][4];
    private final int[][]         which = new int[World.LOD_COUNT][];

    private double  height, steep;
    private int     level, x, z;
    private double  a, b, c;
    private boolean far;

    /** @param tiles finished ones, null for all others; from any thread */
    public LandBelow(Function<TileKey, TerrainTile> tiles) { this.tiles = tiles; }

    /** Goes to a place in the world, which the others then tell about. @return false if nothing is known there */
    public boolean at(double toX, double toZ) {
        for (level = 0; level < World.LOD_COUNT; level++) {
            int    spacing = 1 << level;
            double sx = toX / spacing, sz = toZ / spacing;
            x = (int) Math.floor(sx);
            z = (int) Math.floor(sz);
            if (!have()) continue;
            double u = sx - x, v = sz - z;
            far = u + v > 1;
            a   = far ? u + v - 1 : 1 - u - v;
            b   = far ? 1 - u : v;
            c   = far ? 1 - v : u;
            double ha = height(far ? 1 : 0, far ? 1 : 0), hb = height(0, 1), hc = height(1, 0);
            height = a * ha + b * hb + c * hc;
            steep  = Math.hypot(hb - ha, hc - ha) / spacing;
            return true;
        }
        return false;
    }

    /** Metres above the sea. */
    public double height() { return height; }

    /** Metres that it rises to a metre. */
    public double steep() { return steep; }

    /** 0 to 1: how bare the rock is. */
    public double rock() {
        return (a * (colour(far ? 1 : 0, far ? 1 : 0) >>> 24) + b * (colour(0, 1) >>> 24) + c * (colour(1, 0) >>> 24)) / 255;
    }

    /** 0 to 1: how loose the soil. */
    public double loose() { return a * loose(far ? 1 : 0, far ? 1 : 0) + b * loose(0, 1) + c * loose(1, 0); }

    private double loose(int dx, int dz) { return TYPES[colour(dx, dz) & 0xFF].loose ? 1 : 0; }

    /** Whether there is all of the square at x, z. */
    private boolean have() {
        TileKey key = TileKey.at(level, x, z);
        int[]   now = which[level];
        if (now == null || now[0] != key.x() || now[1] != key.z()) {
            which[level] = new int[] {key.x(), key.z()};
            for (int i = 0; i < 4; i++) known[level][i] = null;
        }
        boolean lastX = Math.floorMod(x, SAMPLES) == SAMPLES - 1, lastZ = Math.floorMod(z, SAMPLES) == SAMPLES - 1;
        for (int i = 0; i < 4; i++) {
            if (i % 2 == 1 && !lastX || i / 2 == 1 && !lastZ) continue;
            if (known[level][i] == null) known[level][i] = tiles.apply(new TileKey(level, key.x() + i % 2, key.z() + i / 2));
            if (known[level][i] == null) return false;
        }
        return true;
    }

    private TerrainTile tile(int dx, int dz) {
        return known[level][(Math.floorMod(x, SAMPLES) + dx) / SAMPLES + (Math.floorMod(z, SAMPLES) + dz) / SAMPLES * 2];
    }

    private int index(int dx, int dz) { return Math.floorMod(z + dz, SAMPLES) * SAMPLES + Math.floorMod(x + dx, SAMPLES); }

    private double height(int dx, int dz) { return tile(dx, dz).heights()[index(dx, dz)]; }

    private int colour(int dx, int dz) { return tile(dx, dz).colours()[index(dx, dz)]; }
}
