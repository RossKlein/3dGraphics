package Ross.Modules.tree;

import Ross.Modules.texture.Noise;

import java.util.List;

/**
 * The part of the canopy that is one tree's own. Every spot belongs to the tree that is nearest, wide ones reaching
 * further, and between two crowns a winding gap stays open. The noise that bends the borders goes by the place in the
 * world, so both sides of a gap run alike.
 */
public final class Cell {

    /** A tree as its neighbours know it: where it stands and about how wide its crown is, metres from its middle. */
    public record Crown(double x, double z, double radius) { }

    private static final int    SEED = 77;
    /** Metres after which the noise repeats, and cells of the coarsest to that. */
    private static final double TILE = 256;
    private static final int    WAVES = 20;
    /** Metres that the borders are bent by, and across the gap, which varies by a share. */
    private static final double BENT = 4.5, GAP = 1.1, UNEVEN = .7;

    private final List<Crown> grove;
    private final Crown       own;

    /** @param self which of the trees it is the cell of */
    public Cell(List<Crown> grove, int self) {
        this.grove = grove;
        this.own   = grove.get(self);
    }

    double x() { return own.x(); }

    double z() { return own.z(); }

    /** Metres to the border from a place, given from the tree's foot. Below 0 beyond it, and large where there is none. */
    double inside(double fromX, double fromZ) {
        double x = own.x() + fromX, z = own.z() + fromZ;
        double wx = x + BENT * noise(x, z, WAVES, 4, SEED), wz = z + BENT * noise(x, z, WAVES, 4, SEED + 1);
        double mine = Math.hypot(wx - own.x(), wz - own.z()) - own.radius(), least = 100;
        for (Crown other : grove) {
            if (other == own) continue;
            least = Math.min(least, (Math.hypot(wx - other.x(), wz - other.z()) - other.radius() - mine) / 2);
        }
        return least - GAP / 2 * (1 + UNEVEN * noise(x, z, 32, 2, SEED + 2));
    }

    /** Metres that there are, level, from a point towards an azimuth until the border, at most {@code most}. */
    double free(V from, double azimuth, double most) {
        double cos = Math.cos(azimuth), sin = Math.sin(azimuth);
        for (double far = .5; far < most; far += .5) {
            if (inside(from.x() + far * cos, from.z() + far * sin) < 0) return far - .5;
        }
        return most;
    }

    /** About -1 to 1, by the place in the world. */
    static double noise(double x, double z, int waves, int octaves, int seed) {
        return Noise.fbm((float) (x / TILE), (float) (z / TILE), waves, waves, octaves, .5f, seed);
    }
}
