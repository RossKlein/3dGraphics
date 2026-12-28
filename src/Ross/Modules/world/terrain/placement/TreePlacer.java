package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockCatalog;
import Ross.Modules.scatter.Layer;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.tree.Species;
import Ross.Modules.tree.Stand;
import Ross.Modules.tree.TreeSquare;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.surface.Surface;
import Ross.Modules.world.terrain.surface.SurfaceProbe;

import java.util.List;
import java.util.function.BooleanSupplier;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Decides where the trees of a world stand. The stand of every one of the {@link Woods} is laid over the ground, and of each
 * tree is asked whether that sort grows where it is and whether the ground will bear it. So trees keep their distance
 * without knowing of each other, and squares can be made in any order. Holds nothing that changes, so any number of
 * threads may use one at once.
 */
public final class TreePlacer implements Scatter {

    /** Metres from a trunk at which the ground is looked at, for a tree of full size, and the most for any. */
    private static final double FOOT = 3, WIDEST = 5;
    private static final double MARGIN = Math.max(Surface.MARGIN, RockCover.MARGIN) + 16;

    /** Metres above the sea and from the water, at least. */
    private static final double LOWEST = 1.2, ASHORE = 9;
    /** Of the ground: how much may be bare rock, metres that it may rise to a metre, and that it may stray from a plane. */
    private static final double BARE = .15, STEEP = .9, ROUGH = 1.3;
    /** Trees by the water are smaller, by this share, up to so many metres from it. */
    private static final double STUNTED = .25, SHELTERED = 200;
    /** Metres from a stream or pond, for a tree of full size. */
    private static final double ASIDE = 1.8;
    /** Times the height of the shapes. */
    private static final double TALL = 1.2;
    /** By streams and ponds they are taller and broader, by these shares, up to so many metres off, and less from there to where they no longer are. */
    private static final double TALLER = .35, BROADER = .12, LUSH = 15, DRY = 90;
    /** Every tree leans up to so many metres to a metre of its height, any way. */
    private static final double LEAN = .05;
    /** Those at the edge of a forest reach out into the open by as much, at least and at most. */
    private static final double REACH_LEAST = .05, REACH_MOST = .10;
    /** Metres from a trunk to where it is looked for open ground, which is how broad the band of those is, and in how many directions. */
    private static final double EDGE = 14;
    private static final int    AROUND = 8;
    /** Share of the trees on slopes that stand straight all the same, and metres over which the others turn upwards, for full size. */
    private static final double STRAIGHT = .25, TURN_LEAST = 2.5, TURN_MOST = 6.5;
    /** Share of the coconut palms that lean towards the sea, and radians that those stray from it to either side. */
    private static final double SEAWARD = .8, ASTRAY = .9;
    /** Metres that a foot is sunk in the ground. */
    private static final double SUNK = .12;

    private final long    seed;
    private final Surface surface;
    private final RockPlacer  rocks;
    private final RockCatalog catalog;

    /** @param rocks that trees keep out of */
    public TreePlacer(long seed, Surface surface, RockPlacer rocks, RockCatalog catalog) {
        this.seed    = seed;
        this.surface = surface;
        this.rocks   = rocks;
        this.catalog = catalog;
    }

    @Override public String      name()   { return "trees"; }
    @Override public List<Layer> layers() { return List.of(TreeSquare.Trees.values()); }
    @Override public double      margin() { return MARGIN; }

    @Override
    public TreeSquare place(SquareKey which, Regions near, BooleanSupplier cancelled) {
        double minX = which.minX(), minZ = which.minZ(), side = which.layer().tile();
        SurfaceProbe probe = surface.probe(near, minX - EDGE, minZ - EDGE, minX + side + EDGE, minZ + side + EDGE);
        RockCover cover = RockCover.of(rocks, catalog, near, minX - WIDEST, minZ - WIDEST, minX + side + WIDEST, minZ + side + WIDEST, cancelled);
        if (cover == null) return null;
        TreeSquare.Builder out = new TreeSquare.Builder(which);
        for (Woods woods : Woods.values()) {
            if (cancelled.getAsBoolean()) return null;
            double size = woods.size;
            woods.stand().within(minX / size, minZ / size, (minX + side) / size, (minZ + side) / size, (number, copyX, copyZ, x, z) ->
                    stand(out, probe, cover, woods, woods.stand().trees.get(number), Hash.of(seed, 1000L * number + woods.ordinal(), copyX, copyZ), x * size, z * size));
        }
        return out.square();
    }

    private void stand(TreeSquare.Builder out, SurfaceProbe probe, RockCover cover, Woods woods, Stand.Tree tree, long dice, double x, double z) {
        boolean palm = woods.palm();
        if (palm && !woods.likely(seed, x, z)) return;
        probe.moveTo(x, z);
        double height = probe.height(), shore = probe.shore();
        if (height < LOWEST || shore < ASHORE || probe.bare() > BARE || probe.water() < ASIDE * woods.size) return;
        // the wind by the sea and the wet of a bank are what palms are made for
        double size = woods.size * (palm ? 1 : 1 - STUNTED * (1 - smoothstep(ASHORE, SHELTERED, shore))), far = Math.min(WIDEST, FOOT * size);
        double lush = palm ? 0 : 1 - smoothstep(LUSH, DRY, probe.water(DRY));
        if (palm ? !woods.palms(probe, seed, x, z) : Woods.at(probe, seed, x, z) != woods) return;

        double west = height(probe, x - far, z), east = height(probe, x + far, z);
        double north = height(probe, x, z - far), south = height(probe, x, z + far);
        double riseX = (east - west) / (2 * far), riseZ = (south - north) / (2 * far), mean = (west + east + north + south) / 4;
        if (Math.hypot(riseX, riseZ) > STEEP || Math.abs(mean - height) > ROUGH * far / FOOT) return;
        if (cover.covers(x, height, z) || cover.covers(x - far, west, z) || cover.covers(x + far, east, z)
                || cover.covers(x, north, z - far) || cover.covers(x, south, z + far)) return;

        // the same few trees come back with every copy of the stand, so they are not to look the same
        long   more = Hash.mix(dice);
        double grown = size * (.9 + .2 * Hash.unit(more));
        int     shape   = Stand.other(tree.shape(), (int) (dice >>> 40));
        Species species = Species.of(Stand.SHAPES.get(shape).habit());

        long tones = Hash.mix(~more);
        int  tone  = species.tone(tree.tint(), Hash.unit(tones), Hash.unit(Hash.mix(tones)), Hash.unit(Hash.mix(tones + 1)));

        long   leans = Hash.mix(tones + 2);
        double much  = Hash.unit(leans), way = 2 * Math.PI * Hash.unit(Hash.mix(leans + 1));
        double leanX = LEAN * much * Math.cos(way), leanZ = LEAN * much * Math.sin(way);
        double turn = tree.turn() + 2 * Math.PI * Hash.unit(dice);
        if (palm) {
            // coconut palms lean over the water, but for a few
            double seaX = shore(probe, x - EDGE, z) - shore(probe, x + EDGE, z), seaZ = shore(probe, x, z - EDGE) - shore(probe, x, z + EDGE);
            if (woods == Woods.COCONUTS && Math.hypot(seaX, seaZ) > 1 && Hash.unit(Hash.mix(leans + 4)) < SEAWARD) {
                turn = Math.atan2(-seaZ, seaX) + ASTRAY * (2 * Hash.unit(Hash.mix(leans + 5)) - 1);
            }
        } else if (!woods.open()) {
            double openX = 0, openZ = 0;
            for (int k = 0; k < AROUND; k++) {
                double a = k * 2 * Math.PI / AROUND, toX = Math.cos(a), toZ = Math.sin(a);
                probe.moveTo(x + EDGE * toX, z + EDGE * toZ);
                Woods there = Woods.at(probe, seed, x + EDGE * toX, z + EDGE * toZ);
                if (there != null && !there.open()) continue;
                openX += toX;
                openZ += toZ;
            }
            double open = Math.hypot(openX, openZ);
            // none if it is as open on the other side
            if (open > .5) {
                double reach = REACH_LEAST + (REACH_MOST - REACH_LEAST) * much;
                leanX = reach * openX / open;
                leanZ = reach * openZ / open;
            }
        }
        double bend     = smoothstep(STRAIGHT, 1, Hash.unit(Hash.mix(leans + 2)));
        double straight = size * (TURN_LEAST + (TURN_MOST - TURN_LEAST) * Hash.unit(Hash.mix(leans + 3)));
        out.add(shape, x, Math.min(height, mean) - SUNK * size, z,
                turn, tree.wide() * grown * (1 + BROADER * lush), tree.tall() * grown * TALL * (1 + TALLER * lush),
                tone, riseX, riseZ, leanX, leanZ, bend, straight, (int) (more & 0xFFFF));
    }

    private static double shore(SurfaceProbe probe, double x, double z) {
        probe.moveTo(x, z);
        return probe.shore();
    }

    private static double height(SurfaceProbe probe, double x, double z) {
        probe.moveTo(x, z);
        return probe.height();
    }
}