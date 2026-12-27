package Ross.Modules.world.terrain.placement;

import Ross.Modules.accent.Accent;
import Ross.Modules.accent.AccentSize;
import Ross.Modules.accent.AccentSquare;
import Ross.Modules.accent.Accents;
import Ross.Modules.grass.GrassPatches;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.scatter.Layer;
import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.world.terrain.region.Biome;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.surface.GroundType;
import Ross.Modules.world.terrain.surface.Surface;
import Ross.Modules.world.terrain.surface.SurfaceProbe;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Decides where bushes, moss, dead wood and the like stand. {@link #count} says how many a square has in each biome, and is
 * the place to change that. They come in groups that all sizes share, so that ferns stand round the bushes, and in each part
 * of the land one kind of a size is more common than the others. Holds nothing that changes, so any number of threads may
 * use one at once.
 */
public final class AccentPlacer implements Scatter {

    /**
     * How many stand in a square of each size, on average where all of it is of that biome: large ones to 256 by 256 m, middle
     * ones to 128 by 128 m, small ones to 64 by 64 m. What is seen of them all at once is to be 100,000 to 200,000 vertices.
     */
    private static int count(AccentSize size, Biome biome) {
        int[] counts = switch (biome) {
            case WATER        -> new int[] { 0,  0,  0};
            case SAND         -> new int[] { 2,  4,  4};
            case ROCKY_BEACH  -> new int[] { 3,  5,  4};
            case COAST_GRASS  -> new int[] {12, 14,  8};
            case DRY_SCRUB    -> new int[] {12, 20,  6};
            case GRASSLAND    -> new int[] {10, 10,  8};
            case CLEARING     -> new int[] {14, 13, 16};
            case LIGHT_CANOPY -> new int[] {12, 13, 26};
            case DENSE_JUNGLE -> new int[] {11, 14, 34};
            case SWAMP_FOREST -> new int[] {12, 14, 30};
            case CLOUD_FOREST -> new int[] {12, 14, 34};
        };
        return counts[size.ordinal()];
    }

    /** Spots along a side of a square, by size: the most that there may be, with room for groups. */
    private static final int[] SPOTS = {12, 14, 16};

    /** Metres over which groups come and go, the noise at which they begin and are full, and what stands between them, as a share of the average. */
    private static final double GROUPS = 46, GROUP_FROM = .36, GROUP_FULL = .64, BETWEEN = .3;
    /** Metres of a part of the land where one kind of a size is found most, and the share that it has there. */
    private static final double PART = 60, OWN = .5;

    /** Metres above the sea: the least for what grows, and between which the sea leaves what it carries. */
    private static final double LOWEST = 1.4, STRAND_FROM = .45, STRAND_TO = 1.5;
    /** Metres from the coastline up to which it does, and times the usual count of a beach that there is of it. */
    private static final double STRAND = 45, WASHED_UP = 2.2;
    /** Metres from the coastline from which on those stand that are not to be near the sea, and the share of them that is left on sand. */
    private static final double FAR_BACK = 60, SELDOM = .5;
    /** Metres from a stream or pond: the least for all, the most for what stands at the waterside, and up to where the ground is wetter. */
    private static final double DRY_FEET = .8, WATERSIDE = 14, SOAKED = 40;
    /** From which dampness on the ground counts as wet, and by how much that strays over patches of so many metres. */
    private static final double WET = .5, STRAY = .35, PATCH = 38;
    private static final double BARE = .2, STEEP = .8;
    /** How uneven the ground may be under what lies on it, as a share of its size. */
    private static final double UNEVEN = .07;
    private static final double SMALLEST = .75, LARGEST = 1.25;

    private static final double MARGIN = Math.max(Surface.MARGIN, RockCover.MARGIN) + 24;
    /** Metres round a square at which the ground may be asked for. */
    private static final double AROUND = GrassPatches.CREST_REACH + 2;

    /** What grows of one size in one biome, by its place in {@link Accents#ALL}. */
    private static final Map<AccentSize, Map<Biome, int[]>> KINDS = new EnumMap<>(AccentSize.class);

    /** The same for the open sand and gravel of beaches and dunes. */
    private static final Map<AccentSize, int[]> ON_SAND = new EnumMap<>(AccentSize.class);

    static {
        for (AccentSize size : AccentSize.values()) {
            List<Integer> sandy = new ArrayList<>();
            for (int i = 0; i < Accents.ALL.size(); i++) {
                Accent one = Accents.ALL.get(i);
                if (AccentSize.of(one) == size && one.onSand() != Accent.OnSand.NEVER) sandy.add(i);
            }
            ON_SAND.put(size, sandy.stream().mapToInt(i -> i).toArray());
            Map<Biome, int[]> here = new EnumMap<>(Biome.class);
            for (Biome biome : Biome.values()) {
                List<Integer> found = new ArrayList<>();
                for (int i = 0; i < Accents.ALL.size(); i++) {
                    Accent one = Accents.ALL.get(i);
                    if (AccentSize.of(one) == size && one.biomes().contains(biome)) found.add(i);
                }
                here.put(biome, found.stream().mapToInt(i -> i).toArray());
            }
            KINDS.put(size, here);
        }
    }

    private final long        seed;
    private final Surface     surface;
    private final RockPlacer  rocks;
    private final RockCatalog catalog;

    /** @param rocks that nothing is to stand in */
    public AccentPlacer(long seed, Surface surface, RockPlacer rocks, RockCatalog catalog) {
        this.seed    = seed;
        this.surface = surface;
        this.rocks   = rocks;
        this.catalog = catalog;
    }

    @Override public String      name()   { return "accents"; }
    @Override public List<Layer> layers() { return List.of(AccentSize.values()); }
    @Override public double      margin() { return MARGIN; }

    /** @param x of its foot, as are {@code y} and {@code z} */
    private record Placed(int number, int variant, double x, double y, double z, double[] turn, double scale, double damp, double tone) { }

    @Override
    public Square place(SquareKey which, Regions near, BooleanSupplier cancelled) {
        AccentSize size = (AccentSize) which.layer();
        double minX = which.minX(), minZ = which.minZ(), side = size.tile();
        List<Placed> out = new ArrayList<>();
        SurfaceProbe probe = surface.probe(near, minX - AROUND, minZ - AROUND, minX + side + AROUND, minZ + side + AROUND);
        int    spots = SPOTS[size.ordinal()];
        double apart = side / spots;
        for (int j = 0; j < spots; j++) {
            if (cancelled.getAsBoolean()) return null;
            for (int i = 0; i < spots; i++) {
                long   key = Hash.of(seed, 8100 + size.ordinal(), (long) which.x() * spots + i, (long) which.z() * spots + j);
                double x = minX + (i + .05 + .9 * Hash.unit(Hash.mix(key + 1))) * apart, z = minZ + (j + .05 + .9 * Hash.unit(Hash.mix(key + 2))) * apart;
                Placed one = stand(size, probe, key, x, z, spots * spots);
                if (one != null) out.add(one);
            }
        }
        if (!out.isEmpty()) {
            RockCover cover = RockCover.of(rocks, catalog, near, minX, minZ, minX + side, minZ + side, cancelled);
            if (cover == null) return null;
            out.removeIf(one -> cover.covers(one.x, one.y, one.z));
        }
        return square(which, out);
    }

    /** What stands at a spot, or null. */
    private Placed stand(AccentSize size, SurfaceProbe probe, long key, double x, double z, int spots) {
        double group = smoothstep(GROUP_FROM, GROUP_FULL, Hash.noise(seed, 81, x, z, GROUPS));
        // half of the land is in a group, about
        double often = (BETWEEN + 2 * (1 - BETWEEN) * group) / spots, dice = Hash.unit(Hash.mix(key + 3));
        if (dice >= 40 * often * WASHED_UP) return null;

        probe.moveTo(x, z);
        double  height = probe.height(), shore = probe.shore(), water = probe.water();
        boolean strand = height > STRAND_FROM && height < STRAND_TO && shore > 0 && shore < STRAND && probe.ground().loose;
        if (height < LOWEST && !strand || water < DRY_FEET || probe.bare() > BARE) return null;
        GroundType ground = probe.ground();
        double damp = probe.damp() + .3 * (1 - smoothstep(0, SOAKED, probe.water(SOAKED))) + STRAY * (Hash.noise(seed, 82, x, z, PATCH) - .5) - WET;
        // dunes are sand with patches of grass, and only in those stands what grows on the green coast
        boolean open  = ground.loose && !(ground == GroundType.DUNES && !strand && inGrass(probe, x, z, height));
        Biome   biome = !open ? biome(ground) : ground == GroundType.ROCKY_BEACH ? Biome.ROCKY_BEACH : Biome.SAND;
        if (biome == null || dice >= count(size, biome) * often * (strand ? WASHED_UP : 1)) return null;

        int[]  grow   = open && !strand ? ON_SAND.get(size) : KINDS.get(size).get(biome);
        double back   = open && !strand && shore < FAR_BACK ? 0 : 1, stones = open && !strand && ground != GroundType.ROCKY_BEACH ? 0 : 1;
        int    number = kind(size, grow, damp > 0, strand, water < WATERSIDE || biome == Biome.SWAMP_FOREST, back, stones, x, z, key);
        if (number < 0) return null;
        Accent accent = Accents.ALL.get(number);
        // not by its weight among the others, as it may be the only one of its size
        if (open && accent.onSand() == Accent.OnSand.SELDOM_FAR_BACK && Hash.unit(Hash.mix(key + 9)) > SELDOM) return null;

        double scale = SMALLEST + (LARGEST - SMALLEST) * Hash.unit(Hash.mix(key + 4)), far = .3 * accent.metres() * scale;
        double west = height(probe, x - far, z), east = height(probe, x + far, z), north = height(probe, x, z - far), south = height(probe, x, z + far);
        double riseX = (east - west) / (2 * far), riseZ = (south - north) / (2 * far), rise = Math.hypot(riseX, riseZ), mean = (west + east + north + south) / 4;
        if (rise > STEEP) return null;
        double lies = lies(accent.sort());
        if (lies == 1 && Math.abs(mean - height) > UNEVEN * accent.metres()) return null;

        double turn = 2 * Math.PI * Hash.unit(Hash.mix(key + 5));
        if (accent.place() == Accent.Place.WINDY) turn = 1.1 + 1.2 * (Hash.noise(seed, 83, x, z, 500) - .5) + .12 * turn;
        // the line that waves leave, and what they roll up the beach
        if (accent.place() == Accent.Place.STRAND) turn = Math.atan2(riseX, riseZ) + (turn > Math.PI ? Math.PI : 0) + .12 * (turn - Math.PI);
        // what stands upright on a slope would be in the air on its lower side
        double foot = (lies == 1 ? Math.min(height, mean) : height) - (1 - lies) * rise * .12 * accent.metres() * scale;
        double look = accent.damp() == Accent.Damp.ANY ? Math.max(-1, Math.min(1, 3 * damp)) : 0;
        return new Placed(number, (int) Math.floorMod(Hash.mix(key + 6), (long) Accent.VARIANTS), x, foot, z,
                Laying.turn(turn, -lies * riseX, -lies * riseZ), scale, look, 2 * Hash.unit(Hash.mix(key + 7)) - 1);
    }

    /** Whether a place on the dunes is in a patch of their grass. */
    private static boolean inGrass(SurfaceProbe probe, double x, double z, double height) {
        double reach = GrassPatches.CREST_REACH;
        double beside = (height(probe, x - reach, z) + height(probe, x + reach, z) + height(probe, x, z - reach) + height(probe, x, z + reach)) / 4;
        return GrassPatches.ofCoast(x, z, height - beside);
    }

    /**
     * One of the kinds that grow there, or -1 if there is none.
     *
     * @param here   those to choose from
     * @param back   0 where those may not stand that keep away from the sea, or else 1
     * @param stones 0 where those may not that need gravel, or else 1
     */
    private int kind(AccentSize size, int[] here, boolean wet, boolean strand, boolean waterside, double back, double stones, double x, double z, long key) {
        double all = 0;
        double[] weights = new double[here.length];
        for (int i = 0; i < here.length; i++) {
            Accent one = Accents.ALL.get(here[i]);
            boolean fits = strand ? one.place() == Accent.Place.STRAND
                    : one.damp().grows(wet) && one.place() != Accent.Place.STRAND && (one.place() != Accent.Place.WATERSIDE || waterside);
            weights[i] = fits ? often(one.sort()) : 0;
            if (one.onSand() == Accent.OnSand.SELDOM_FAR_BACK) weights[i] *= back;
            if (one.onSand() == Accent.OnSand.ON_GRAVEL) weights[i] *= stones;
            all += weights[i];
        }
        if (all == 0) return -1;
        long   draw = Hash.mix(key + 8);
        double bentX = x + 30 * (Hash.noise(seed, 84, x, z, 24) - .5), bentZ = z + 30 * (Hash.noise(seed, 85, x, z, 24) - .5);
        if (Hash.unit(draw) < OWN) draw = Hash.of(seed, 86 + size.ordinal(), (long) Math.floor(bentX / PART), (long) Math.floor(bentZ / PART));
        double left = all * Hash.unit(Hash.mix(draw + 1));
        for (int i = 0; i < here.length; i++) {
            left -= weights[i];
            if (left < 0 && weights[i] > 0) return here[i];
        }
        return -1;
    }

    private static double often(Accent.Sort sort) {
        return switch (sort) {
            case BUSH, THICKET, DRY, UNDERGROWTH -> 1;
            case MOSS                            -> .7;
            case DEADWOOD                        -> .55;
        };
    }

    /** How far it follows the slope of the ground: 1 for what lies on it. */
    private static double lies(Accent.Sort sort) {
        return switch (sort) {
            case MOSS, DEADWOOD -> 1;
            case THICKET        -> .8;
            case UNDERGROWTH    -> .4;
            case DRY, BUSH      -> .3;
        };
    }

    /** Null where nothing grows. */
    private static Biome biome(GroundType ground) {
        return switch (ground) {
            case SAND, WET_SAND -> Biome.SAND;
            case ROCKY_BEACH    -> Biome.ROCKY_BEACH;
            case COAST_GRASS, DUNES -> Biome.COAST_GRASS;
            case DRY_SCRUB      -> Biome.DRY_SCRUB;
            case GRASSLAND      -> Biome.GRASSLAND;
            case CLEARING       -> Biome.CLEARING;
            case LIGHT_CANOPY   -> Biome.LIGHT_CANOPY;
            case DENSE_JUNGLE   -> Biome.DENSE_JUNGLE;
            case SWAMP_FOREST   -> Biome.SWAMP_FOREST;
            case CLOUD_FOREST   -> Biome.CLOUD_FOREST;
            case MUD            -> null;
        };
    }

    private static double height(SurfaceProbe probe, double x, double z) {
        probe.moveTo(x, z);
        return probe.height();
    }

    private static AccentSquare square(SquareKey key, List<Placed> placed) {
        int     count = placed.size();
        short[] kind  = new short[count];
        float[] place = new float[count * Square.PLACE], radius = new float[count];
        int[]   look  = new int[count * AccentSquare.LOOK];
        float   minY  = count == 0 ? 0 : Float.MAX_VALUE, maxY = count == 0 ? 0 : -Float.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            Placed one    = placed.get(i);
            Accent accent = Accents.ALL.get(one.number);
            int    at = i * Square.PLACE, to = i * AccentSquare.LOOK;
            kind[i]       = (short) (one.number * Accent.VARIANTS + one.variant);
            place[at]     = (float) (one.x - key.minX());
            place[at + 1] = (float) one.y;
            place[at + 2] = (float) (one.z - key.minZ());
            place[at + 3] = (float) one.scale;
            look[to]      = RockPacking.pair(one.turn[0], one.turn[1]);
            look[to + 1]  = RockPacking.pair(one.turn[2], one.turn[3]);
            look[to + 2]  = RockPacking.pair(one.damp, one.tone);
            // larger than what the kind says of itself, which is only about so
            radius[i] = (float) (.75 * Math.hypot(accent.metres(), accent.high() * accent.sort().scale) * one.scale);
            minY = Math.min(minY, (float) one.y - radius[i]);
            maxY = Math.max(maxY, (float) one.y + 2 * radius[i]);
        }
        return new AccentSquare(key, kind, place, look, radius, minY, maxY);
    }
}
