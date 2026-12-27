package Ross.Modules.world.terrain.placement;

import Ross.Modules.tree.Stand;
import Ross.Modules.tree.Stand.Mix;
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
    LONE     (.95, .16, new Mix().of(PARASOL, 60).of(TWISTED, 20).of(ROUND, 20));

    private static final long SEED = 7000;
    /** Metres after which a stand repeats, for trees of full size: far enough that its patches are not seen twice. */
    private static final double SIDE = 2048;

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

    Stand planted() { return new Stand(SEED + ordinal(), SIDE, perHectare, mix); }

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

    private static Woods grove(long seed, double x, double z) { return Hash.noise(seed, 505, x, z, 80) > GROVES ? OPEN : LONE; }
}