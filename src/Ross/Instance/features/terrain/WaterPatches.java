package Ross.Instance.features.terrain;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.Mirror;
import Ross.Modules.world.terrain.stream.TerrainStore;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The water along the shores of streams and ponds around the camera in square patches, each looked at once and then kept while it is near. Those out
 * in the open are left out: trees are too far from there to be seen in the water. GL thread only.
 */
final class WaterPatches {

    /** Metres along a side of a patch, and to each side of the camera that they are looked for. */
    private static final int   SIDE = 48, REACH = 432;
    /** The level of the tiles that are asked, whose points are 4 m apart and reach 512 m, and metres that water has to be deep. */
    private static final int   LEVEL = 2;
    private static final float DEEP = .05f;
    /** How many are looked at in a frame at the most. */
    private static final int   AT_ONCE = 24;

    /** One that has been looked at. @param mirror null if there is no water, or nothing else */
    private record Patch(int x, int z, Mirror mirror) { }

    private final TerrainStore      store;
    private final Map<Long, Patch>  known = new HashMap<>();
    private final List<Mirror>      found = new ArrayList<>();
    private int     midX, midZ;
    private boolean missing = true;

    WaterPatches(TerrainStore store) { this.store = store; }

    /** All with a shore that have been looked at so far, in no order. */
    List<Mirror> found() { return found; }

    void update(Vec3f camera) {
        int x = (int) Math.floor(camera.x() / SIDE), z = (int) Math.floor(camera.z() / SIDE);
        if (x == midX && z == midZ && !missing) return;
        midX    = x;
        midZ    = z;
        missing = false;
        int around = REACH / SIDE, left = AT_ONCE;
        for (Iterator<Patch> each = known.values().iterator(); each.hasNext(); ) {
            Patch patch = each.next();
            if (Math.abs(patch.x - x) > around + 1 || Math.abs(patch.z - z) > around + 1) each.remove();
        }
        // from the middle outwards
        for (int out = 0; out <= around && left > 0; out++) {
            for (int dz = -out; dz <= out; dz++) {
                for (int dx = -out; dx <= out; dx += Math.abs(dz) == out ? 1 : Math.max(1, 2 * out)) {
                    long key = key(x + dx, z + dz);
                    if (known.containsKey(key)) continue;
                    Patch patch = left-- > 0 ? look(x + dx, z + dz) : null;
                    if (patch == null) missing = true; else known.put(key, patch);
                }
            }
        }
        missing |= left <= 0;
        found.clear();
        for (Patch patch : known.values()) if (patch.mirror != null) found.add(patch.mirror);
    }

    private static long key(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }

    /** Null if its ground is not there yet. */
    private Patch look(int patchX, int patchZ) {
        int     spacing = 1 << LEVEL, count = SIDE / spacing;
        // The levels of the water, one more to each side, to tell which places are at a bank.
        float[] level = new float[(count + 2) * (count + 2)];
        for (int j = 0; j < count + 2; j++) {
            for (int i = 0; i < count + 2; i++) {
                int x = patchX * count + i - 1, z = patchZ * count + j - 1;
                TerrainTile tile = store.tile(TileKey.at(LEVEL, x, z));
                if (tile == null) return null;
                int at = Math.floorMod(z, TileKey.SAMPLES) * TileKey.SAMPLES + Math.floorMod(x, TileKey.SAMPLES);
                level[j * (count + 2) + i] = tile.water() == null || tile.water()[4 * at] < DEEP ? Float.NaN : tile.heights()[at] + tile.water()[4 * at];
            }
        }
        Vec3f   best  = null;
        double  least = Double.MAX_VALUE;
        boolean shore = false;
        for (float each : level) shore |= Float.isNaN(each);
        if (!shore) return new Patch(patchX, patchZ, null);
        for (int j = 1; j <= count; j++) {
            for (int i = 1; i <= count; i++) {
                int at = j * (count + 2) + i;
                if (Float.isNaN(level[at])) continue;
                // near the middle, but rather not at a bank
                double away = Math.hypot(i - .5 * (count + 1), j - .5 * (count + 1)) * spacing;
                for (int next : new int[] {at - 1, at + 1, at - count - 2, at + count + 2}) if (Float.isNaN(level[next])) away += SIDE / 4.0;
                if (away >= least) continue;
                least = away;
                best  = new Vec3f((patchX * count + i - 1) * spacing, level[at], (patchZ * count + j - 1) * spacing);
            }
        }
        return new Patch(patchX, patchZ, best == null ? null : new Mirror(best));
    }
}
