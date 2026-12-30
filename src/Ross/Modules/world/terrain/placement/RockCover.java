package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.world.terrain.region.Regions;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Knows where the rocks of a stretch of land cover the ground, for what cannot stand in them. Goes by the same rough
 * shapes that the rocks are laid by, not by their meshes.
 */
final class RockCover {

    /** Sizes that matter, and metres that one may reach out of its square. */
    private static final RockSize[] SIZES = {RockSize.COLOSSAL, RockSize.HUGE, RockSize.LARGE};
    private static final double[]   OUT   = {140, 60, 28};

    /** How far beyond a stretch of land regions are asked for. */
    static final double MARGIN = RockPlacer.MARGIN + RockSize.COLOSSAL.tile + OUT[0];

    /** Times the size that a rock is taken to have: a mesh may stray from its box. */
    private static final double ROOM = 1.12;
    /** Metres above the ground at which it is asked whether a rock is there. */
    private static final double[] ABOVE = {.3, 3, 8};
    /** Share by which a plate has to stand out to count, and metres that the ground may be from where it is bent to. */
    private static final double SHOWN = .04, NEAR = 10;

    /**
     * One rock.
     *
     * @param back turn from the world to the mesh
     * @param half of its size, metres, or for a plate only its scale
     * @param lies for a plate, the {@link PlateLie}s of its square, with its own from {@code lie}
     */
    private record Rock(double x, double y, double z, double[] back, double[] half, double radius, int[] lies, int lie) {

        boolean covers(double px, double py, double pz) {
            double dx = px - x, dy = py - y, dz = pz - z;
            if (dx * dx + dz * dz > radius * radius) return false;
            double[] p = Laying.rotate(back, dx, dy, dz);
            if (lies != null) return plate(p);
            double a = p[0] / half[0], b = p[1] / half[1], c = p[2] / half[2];
            // between a box and an ellipsoid
            return a * a * a * a + b * b * b * b + c * c * c * c < 1;
        }

        private boolean plate(double[] p) {
            double u = (p[0] / half[0] / PlateLie.HALF_WIDTH + 1) / 2 * (PlateLie.SIDE - 1);
            double v = (p[1] / half[0] / PlateLie.HALF_HEIGHT + 1) / 2 * (PlateLie.SIDE - 1);
            if (u < 0 || v < 0 || u > PlateLie.SIDE - 1 || v > PlateLie.SIDE - 1) return false;
            int word = lies[lie + 2 * ((int) Math.round(v) * PlateLie.SIDE + (int) Math.round(u))];
            double bent = (short) word / 32767.0 * PlateLie.FURTHEST, out = (word >>> 16) / 65535.0;
            return out > SHOWN && Math.abs(p[2] - bent) < NEAR;
        }
    }

    private final List<Rock> rocks;

    private RockCover(List<Rock> rocks) { this.rocks = rocks; }

    /**
     * The rocks that reach into a rectangle, or null if cancelled.
     *
     * @param near has every region within {@link #MARGIN}
     */
    static RockCover of(RockPlacer placer, RockCatalog catalog, Regions near, double minX, double minZ, double maxX, double maxZ,
                        BooleanSupplier cancelled) {
        List<Rock> found = new ArrayList<>();
        for (int s = 0; s < SIZES.length; s++) {
            double side = SIZES[s].tile, out = OUT[s];
            for (int j = (int) Math.floor((minZ - out) / side); j * side < maxZ + out; j++) {
                for (int i = (int) Math.floor((minX - out) / side); i * side < maxX + out; i++) {
                    RockTile tile = placer.place(new SquareKey(SIZES[s], i, j), near, cancelled);
                    if (tile == null) return null;
                    for (int n = 0; n < tile.count(); n++) {
                        Rock rock = rock(tile, n, catalog.kinds().get(tile.kind()[n]));
                        if (rock.x + rock.radius > minX && rock.x - rock.radius < maxX
                                && rock.z + rock.radius > minZ && rock.z - rock.radius < maxZ) found.add(rock);
                    }
                }
            }
        }
        return new RockCover(found);
    }

    private static Rock rock(RockTile tile, int n, RockKind kind) {
        int      at = n * RockTile.PLACE, look = n * RockTile.LOOK;
        double   scale = tile.place()[at + 3];
        int      xy = tile.look()[look], zw = tile.look()[look + 1];
        double[] turn = {(short) xy / 32767.0, (xy >> 16) / 32767.0, (short) zw / 32767.0, (zw >> 16) / 32767.0};
        double[] up = Laying.rotate(turn, 0, Laying.rise(kind) * scale, 0), half = Laying.half(kind);
        boolean  plate = kind.form() == RockKind.Form.PLATE;
        for (int i = 0; i < 3; i++) half[i] = plate ? scale : half[i] * scale * ROOM;
        return new Rock(tile.key().minX() + tile.place()[at] + up[0], tile.place()[at + 1] + up[1], tile.key().minZ() + tile.place()[at + 2] + up[2],
                new double[] {-turn[0], -turn[1], -turn[2], turn[3]}, half, tile.radius()[n],
                plate ? tile.lies() : null, plate ? tile.look()[look + 2] * PlateLie.WORDS : 0);
    }

    /** Whether a rock is on the ground at a place, or a little above it. */
    boolean covers(double x, double ground, double z) {
        for (Rock rock : rocks) {
            if (rock.lies != null) {
                if (rock.covers(x, ground, z)) return true;
                continue;
            }
            for (double above : ABOVE) if (rock.covers(x, ground + above, z)) return true;
        }
        return false;
    }
}