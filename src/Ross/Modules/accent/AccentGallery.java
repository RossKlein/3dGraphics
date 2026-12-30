package Ross.Modules.accent;

import Ross.Modules.accent.Accent.Sort;
import Ross.Modules.grass.Grass;
import Ross.Modules.grass.GrassGallery.Bed;
import Ross.Modules.grass.GrassGallery.Shape;
import Ross.Modules.world.terrain.region.Biome;
import Ross.Modules.world.terrain.surface.GroundType;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * What the gallery of the {@link Accents} shows: an avenue with a slot for every biome from the beach to the cloud forest, on
 * its left the dry ground of the biome and on its right the wet. In each, next to the avenue, everything that grows there stands
 * in rows with its variants side by side, the lowest in front; behind them it is strewn about in the biome's grass, as it
 * might be in the world.
 */
public final class AccentGallery {

    /**
     * One thing at its place.
     *
     * @param turn  radians
     * @param size  times its own
     * @param damp  -1 to 1: how what grows on any ground looks on this one; 0 for what grows on no other
     */
    public record Stand(Accent accent, int variant, Biome biome, boolean wet, double x, double z, double turn, double size, double damp) { }

    private static final double WIDE = 84, BETWEEN = 12, PATH = 7;
    /** Metres between rows and between kinds, and between the variants of one. */
    private static final double APART = 3.5, KINDS_APART = 5, ALIKE_APART = 1.5;
    /** Metres deep that things are strewn about, and how often a place for one is tried. */
    private static final double WILD = 62;
    private static final int    TRIED = 210;

    private static final List<Biome> BIOMES = List.of(Biome.SAND, Biome.ROCKY_BEACH, Biome.COAST_GRASS, Biome.DRY_SCRUB, Biome.GRASSLAND,
            Biome.CLEARING, Biome.LIGHT_CANOPY, Biome.DENSE_JUNGLE, Biome.SWAMP_FOREST, Biome.CLOUD_FOREST);

    public static final List<Stand> STANDS;
    public static final List<Bed>   BEDS;

    static {
        List<Stand> stands = new ArrayList<>();
        List<Bed>   beds   = new ArrayList<>(), grass = new ArrayList<>();
        for (Biome biome : BIOMES) for (int wet = 0; wet < 2; wet++) fill(biome, wet == 1, stands, beds, grass);
        beds.addAll(grass);
        STANDS = List.copyOf(stands);
        BEDS   = List.copyOf(beds);
    }

    private AccentGallery() { }

    private static double middle(Biome biome) { return (BIOMES.indexOf(biome) - (BIOMES.size() - 1) / 2.0) * (WIDE + BETWEEN); }

    private static void fill(Biome biome, boolean wet, List<Stand> stands, List<Bed> beds, List<Bed> grass) {
        List<Accent> here = Accents.ALL.stream().filter(one -> one.biomes().contains(biome) && one.damp().grows(wet)).toList();
        double left = middle(biome) - WIDE / 2, from = PATH, side = wet ? 1 : -1;
        for (Sort sort : Sort.values()) {
            double x = left, deep = 0;
            from += deep;
            for (Accent one : here) {
                if (one.sort() != sort) continue;
                double wide = Accent.VARIANTS * one.metres() + (Accent.VARIANTS - 1) * ALIKE_APART;
                if (x > left && x + wide > left + WIDE) {
                    from += deep + APART;
                    x     = left;
                    deep  = 0;
                }
                deep = Math.max(deep, one.metres());
                for (int k = 0; k < Accent.VARIANTS; k++) {
                    stands.add(stand(one, k, biome, wet, x + one.metres() / 2 + k * (one.metres() + ALIKE_APART), side * (from + one.metres() / 2), 0, 1));
                }
                x += wide + KINDS_APART;
            }
            if (deep > 0) from += deep + APART;
        }
        double to = from + WILD;
        strew(here, biome, wet, left, from + 4, side, stands);
        float x0 = (float) left - 2, x1 = (float) (left + WIDE) + 2;
        beds.add(new Bed(null, ground(biome), Shape.WHOLE, x0, (float) Math.min(side * (PATH - 3), side * to), x1, (float) Math.max(side * (PATH - 3), side * to), wet ? 1 : -1));
        Grass kind = grass(biome, wet);
        if (kind != null) grass.add(new Bed(kind, null, Shape.WHOLE, x0, (float) Math.min(side * from, side * to), x1, (float) Math.max(side * from, side * to), 0));
    }

    /** Throws things at random and keeps those that are clear of the others. */
    private static void strew(List<Accent> here, Biome biome, boolean wet, double left, double from, double side, List<Stand> stands) {
        if (here.isEmpty()) return;
        SplittableRandom random = new SplittableRandom(biome.ordinal() * 71L + (wet ? 1 : 0));
        List<Stand>      out = new ArrayList<>();
        for (int k = 0; k < TRIED; k++) {
            Accent one = here.get(random.nextInt(here.size()));
            if (random.nextDouble() > often(one.sort())) continue;
            double x = left + random.nextDouble() * WIDE, z = from + random.nextDouble() * (WILD - 8), size = .75 + .5 * random.nextDouble();
            boolean clear = true;
            for (Stand other : out) {
                clear &= Math.hypot(other.x - x, other.z - side * z) > .42 * (other.size * other.accent.metres() + size * one.metres());
            }
            if (clear) out.add(stand(one, random.nextInt(Accent.VARIANTS), biome, wet, x, side * z, random.nextDouble() * 2 * Math.PI, size));
        }
        stands.addAll(out);
    }

    private static double often(Sort sort) {
        return switch (sort) {
            case MOSS, UNDERGROWTH -> 1;
            case DRY, THICKET      -> .8;
            case BUSH              -> .5;
            case DEADWOOD          -> .35;
        };
    }

    private static Stand stand(Accent one, int variant, Biome biome, boolean wet, double x, double z, double turn, double size) {
        return new Stand(one, variant, biome, wet, x, z, turn, size, one.damp() != Accent.Damp.ANY ? 0 : wet ? 1 : -1);
    }

    private static GroundType ground(Biome biome) {
        return switch (biome) {
            case WATER, SAND  -> GroundType.SAND;
            case ROCKY_BEACH  -> GroundType.ROCKY_BEACH;
            case COAST_GRASS  -> GroundType.COAST_GRASS;
            case DRY_SCRUB    -> GroundType.DRY_SCRUB;
            case GRASSLAND    -> GroundType.GRASSLAND;
            case CLEARING     -> GroundType.CLEARING;
            case LIGHT_CANOPY -> GroundType.LIGHT_CANOPY;
            case DENSE_JUNGLE -> GroundType.DENSE_JUNGLE;
            case SWAMP_FOREST -> GroundType.SWAMP_FOREST;
            case CLOUD_FOREST -> GroundType.CLOUD_FOREST;
        };
    }

    private static Grass grass(Biome biome, boolean wet) {
        return switch (biome) {
            case WATER, SAND, ROCKY_BEACH                               -> null;
            case COAST_GRASS                                            -> Grass.COAST;
            case DRY_SCRUB                                              -> Grass.DRY;
            case GRASSLAND                                              -> wet ? Grass.MEADOW : Grass.DRY;
            case CLEARING                                               -> Grass.MEADOW;
            case LIGHT_CANOPY, DENSE_JUNGLE, SWAMP_FOREST, CLOUD_FOREST -> Grass.SHADE;
        };
    }

    /** What stands nearest to a point, for the screen: its name, where it grows and how warm it is there. */
    public static String nearest(double x, double z) {
        Stand  best = null;
        double least = Double.POSITIVE_INFINITY;
        for (Stand one : STANDS) {
            double away = Math.hypot(one.x - x, one.z - z) - .4 * one.size * one.accent.metres();
            if (away >= least) continue;
            least = away;
            best  = one;
        }
        return best == null ? "" : best.accent.title() + " " + (best.variant + 1) + " (" + best.accent.sort().title.toLowerCase(java.util.Locale.ROOT) + ", "
                + best.accent.warmth().title + ")";
    }

    /** The bed that a point is in or next to. */
    public static String place(double x, double z) {
        Biome best = BIOMES.get(0);
        for (Biome one : BIOMES) if (Math.abs(middle(one) - x) < Math.abs(middle(best) - x)) best = one;
        return best.title + (z > 0 ? ", wet" : ", dry");
    }
}
