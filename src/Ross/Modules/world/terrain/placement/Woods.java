package Ross.Modules.world.terrain.placement;

import Ross.Modules.tree.Stand;
import Ross.Modules.tree.Stand.Mix;
import Ross.Modules.world.terrain.surface.GroundType;
import Ross.Modules.world.terrain.surface.SurfaceProbe;

import java.util.Arrays;
import java.util.List;

import static Ross.Modules.tree.Habit.*;
import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * The sorts of forest and of open country with trees, by the tables of {@code docs/v4/forests.md}. Each has a stand that is
 * laid over the whole world, and shows where that sort grows. This is the place to change what grows where.
 */
enum Woods {
    // size of the trees, how many to a hectare if they were of full size, and which
    OLD      (1,   Stand.OLD_JUNGLE, Stand.oldJungle()),
    /** Where old jungle fell and grows back. */
    YOUNG    (.8,  24, new Mix().of(SAPLING, 50).of(PAGODA, 16).of(CANDELABRA, 14).of(ROUND, 12).odd(LEANING, 5).odd(UMBRELLA, 3)),
    LIGHT    (.75, 21, new Mix().of(SAPLING, 34).of(ROUND, 28).of(VASE, 22).odd(CANDELABRA, 5).odd(PAGODA, 5).odd(LEANING, 4).odd(UMBRELLA, 2)),
    SWAMP    (.85, 20, new Mix().of(WEEPING, 44).of(TWIN, 30).of(LEANING, 14).odd(ROUND, 5).odd(OLD_GIANT, 4).odd(UMBRELLA, 3)),
    /** Old growth: a few huge trees hung with vines, and smaller ones wherever those leave room. */
    CLOUD    (1.1, 13, new Mix().of(ANCIENT, 32).of(OLD_GIANT, 18).of(TWISTED, 20).of(WEEPING, 10).odd(ROUND, 12).odd(LEANING, 8)),
    /** The same lower and more crooked, on the heights. */
    CREST    (.6,  17, new Mix().of(TWISTED, 52).of(ROUND, 20).of(FORKED, 16).odd(ANCIENT, 12)),
    /** Groves of a few old, wide trees in grass. */
    OPEN     (1,   5, new Mix().of(PARASOL, 65).of(ROUND, 20).odd(TWISTED, 15)),
    /** Forest in the middle of grass. */
    ISLAND   (.7,  19, new Mix().of(ROUND, 40).of(VASE, 30).odd(TWIN, 8).odd(SAPLING, 8).odd(PARASOL, 6)),
    /** One large tree in some ten hectares: in grass between the groves, and where bushes are to grow, in dry scrub and by the coast. */
    LONE     (.95, .16, new Mix().of(PARASOL, 60).of(TWISTED, 20).of(ROUND, 20)),
    // The palms, which stand among the trees of all others: see palms().
    /** Groves on the shore, with gaps between. */
    COCONUTS (1,   27,  new Mix().of(COCONUT, 1)),
    /** Thickets on the banks of rivers and ponds, and a broken wall round dense jungle. Large, or they are lost among the trees. */
    CANES    (1.9, 110, new Mix().of(CANE, 1));

    private static final long SEED = 7000;
    /** Metres after which a stand repeats, for trees of full size: far enough that its patches are not seen twice. */
    private static final double SIDE = 2048;
    /** The same for palms, of which there is one kind to a stand, and noise says where. */
    private static final double PALM_SIDE = 512;

    /** Noise from which on there is a grove of coconut palms, and within it a clump, and metres across those. */
    private static final double GROVE = .48, CLUMP = .36, GROVE_WIDE = 150, CLUMP_WIDE = 32;
    /** Noise from which on such a grove is there at all, which leaves one in four, and metres across it. Lower: more groves, each as before. */
    private static final double KEPT = .66, KEPT_WIDE = 320;
    /** Metres from the sea up to which they stand at least, and how many more there may be. */
    private static final double INLAND = 35, FURTHER_INLAND = 80;
    /** Metres above the sea up to which they do. */
    private static final double LOW = 28;
    /** The same noise for cane palms on banks, and where jungle ends. */
    private static final double BANK = .46, BANK_WIDE = 45, WALL = .40, WALL_WIDE = 60;
    /** Metres from the water up to which they stand at least, and how many more there may be. */
    private static final double BESIDE = 12, FURTHER = 30;
    /** Metres within dense jungle up to which its edge is. No more than {@link TreePlacer} lets one look aside. */
    private static final double RIM = 14;

    /** Times the size that the shapes are grown at, for all of them. The rest of their height is in their trunks. */
    private static final double GRAND = 1.35;

    /** Metres above the sea between which cloud forest gives way to that of the heights, and by how much that strays. */
    private static final double CREST_FROM = 340, CREST_TO = 480, STRAY = 90;

    /** The noise from which on there is a grove in the grass. */
    private static final double GROVES = .70;

    /** Times the size of the shapes. The stand is laid out as many times smaller, too. */
    final double size;
    private final double perHectare;
    private final Mix    mix;

    Woods(double size, double perHectare, Mix mix) {
        this.size       = size * GRAND;
        this.perHectare = perHectare;
        this.mix        = mix;
    }

    /** All of them, planted at once by several threads when the first is asked for. */
    private static final class Stands {
        // not a lambda: the other threads would wait for this class
        static final List<Stand> ALL = Arrays.stream(values()).parallel().map(Woods::planted).toList();
    }

    /** Whether it is open country and no forest, single trees and groves though it has. */
    boolean open() { return this == OPEN || this == LONE; }

    /** Whether they are palms, which ask {@link #palms} where they may stand and not {@link #at}. */
    boolean palm() { return this == COCONUTS || this == CANES; }

    Stand planted() { return new Stand(SEED + ordinal(), palm() ? PALM_SIDE : SIDE, perHectare, mix); }

    Stand stand() { return Stands.ALL.get(ordinal()); }

    /** What grows at a place, or null for no trees. The noise runs from 0 to 1 and is mostly near the middle. */
    static Woods at(SurfaceProbe ground, long seed, double x, double z) {
        return switch (ground.ground()) {
            case DENSE_JUNGLE -> Hash.noise(seed, 501, x, z, 90) > .74 ? YOUNG : OLD;
            case LIGHT_CANOPY -> LIGHT;
            case SWAMP_FOREST -> SWAMP;
            case CLOUD_FOREST -> {
                double up = ground.height() + STRAY * (Hash.noise(seed, 502, x, z, 70) - .5);
                yield Hash.noise(seed, 503, x, z, 25) < smoothstep(CREST_FROM, CREST_TO, up) ? CREST : CLOUD;
            }
            case GRASSLAND    -> Hash.noise(seed, 504, x, z, 170) > .80 ? ISLAND : grove(seed, x, z);
            case CLEARING     -> grove(seed, x, z);
            case DRY_SCRUB, COAST_GRASS, DUNES -> LONE;
            default           -> null;
        };
    }

    /** Whether there is a grove or thicket of these palms at a place, if the ground is right: soon answered, and mostly no. */
    boolean likely(long seed, double x, double z) {
        if (this == CANES) return bank(seed, x, z) || wall(seed, x, z);
        return Hash.noise(seed, 516, x, z, KEPT_WIDE) > KEPT && Hash.noise(seed, 510, x, z, GROVE_WIDE) > GROVE && Hash.noise(seed, 511, x, z, CLUMP_WIDE) > CLUMP;
    }

    private static boolean bank(long seed, double x, double z) { return Hash.noise(seed, 512, x, z, BANK_WIDE) > BANK; }
    private static boolean wall(long seed, double x, double z) { return Hash.noise(seed, 513, x, z, WALL_WIDE) > WALL; }

    /** Whether the ground is right for these palms at the place that the probe is at, which it may leave. */
    boolean palms(SurfaceProbe ground, long seed, double x, double z) {
        GroundType type = ground.ground();
        if (this == COCONUTS) {
            if (ground.height() > LOW || ground.shore() > INLAND + FURTHER_INLAND * Hash.noise(seed, 514, x, z, 70)) return false;
            return switch (type) {
                case SAND, DUNES, COAST_GRASS, GRASSLAND, CLEARING, LIGHT_CANOPY, DENSE_JUNGLE -> true;
                default -> false;
            };
        }
        if (type != GroundType.DENSE_JUNGLE && type != GroundType.LIGHT_CANOPY && type != GroundType.SWAMP_FOREST && type != GroundType.CLEARING) return false;
        if (bank(seed, x, z) && ground.water(BESIDE + FURTHER) < BESIDE + FURTHER * Hash.noise(seed, 515, x, z, 25)) return true;
        if (type != GroundType.DENSE_JUNGLE || !wall(seed, x, z)) return false;
        for (int k = 0; k < 6; k++) {
            ground.moveTo(x + RIM * Math.cos(k * Math.PI / 3), z + RIM * Math.sin(k * Math.PI / 3));
            GroundType there = ground.ground();
            if (there != GroundType.DENSE_JUNGLE && there != GroundType.SWAMP_FOREST && there != GroundType.CLOUD_FOREST) return true;
        }
        return false;
    }

    private static Woods grove(long seed, double x, double z) { return Hash.noise(seed, 505, x, z, 80) > GROVES ? OPEN : LONE; }
}