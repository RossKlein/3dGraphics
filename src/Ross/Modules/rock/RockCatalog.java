package Ross.Modules.rock;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import static Ross.Modules.rock.RockKind.Form.BOULDER;
import static Ross.Modules.rock.RockKind.Form.BROKEN;
import static Ross.Modules.rock.RockKind.Form.CLUSTER;
import static Ross.Modules.rock.RockKind.Form.FACE;
import static Ross.Modules.rock.RockKind.Form.SLAB;
import static Ross.Modules.rock.RockKind.Form.TALL;

/**
 * Which rocks a world has. Follows from the seed alone and takes no time, so rocks can be placed while their meshes are
 * still being made.
 */
public final class RockCatalog {

    /** Settings seeds stay below this, see {@link RockSettings}. */
    private static final int SEEDS = 1_000_000;

    /*
     * The forms of one size and style, taken in turn. The lead style has twice as many rocks of each size as either
     * other style.
     */
    private static final RockKind.Form[] COLOSSAL_FORMS = {FACE, TALL, CLUSTER, BROKEN, FACE, CLUSTER, TALL, FACE,
            CLUSTER, BROKEN};
    private static final RockKind.Form[] HUGE_FORMS   = {CLUSTER, FACE, CLUSTER, TALL, CLUSTER, FACE, CLUSTER, BOULDER};
    private static final RockKind.Form[] MIDDLE_FORMS = {BOULDER, CLUSTER, SLAB, BROKEN, TALL};
    private static final RockKind.Form[] SMALL_FORMS  = {BOULDER, BROKEN, BOULDER, SLAB, BOULDER, BROKEN};

    private final RockCharacter        character;
    private final List<RockKind>       kinds;
    private final List<List<RockKind>> bySizeAndStyle;

    public RockCatalog(long seed) {
        character = RockCharacter.of(seed);
        SplittableRandom random = new SplittableRandom(seed);
        World world = new World(between(random, .8, 1.25), between(random, -6, 6), between(random, .9, 1.1));

        List<RockKind> all = new ArrayList<>();
        List<List<RockKind>> groups = new ArrayList<>();
        for (RockSize size : RockSize.values()) {
            for (RockKind.Style style : RockKind.Style.values()) {
                RockKind.Form[] forms = switch (size) {
                    case COLOSSAL      -> COLOSSAL_FORMS;
                    case HUGE          -> HUGE_FORMS;
                    case LARGE, MEDIUM -> MIDDLE_FORMS;
                    case SMALL         -> SMALL_FORMS;
                };
                int share = count(size) / 4, count = style == character.lead() ? share * 2 : share;
                List<RockKind> group = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    RockKind.Form form = forms[i % forms.length];
                    RockKind kind = new RockKind(all.size(), size, style, form,
                            settings(size, style, form, world, random));
                    all.add(kind);
                    group.add(kind);
                }
                groups.add(List.copyOf(group));
            }
        }
        kinds          = List.copyOf(all);
        bySizeAndStyle = List.copyOf(groups);
    }

    /** Colours and proportions that all rocks of this world share. */
    public RockCharacter character() { return character; }

    /** Every rock, by id. */
    public List<RockKind> kinds() { return kinds; }

    /** The rocks of one size and style; never empty. */
    public List<RockKind> kinds(RockSize size, RockKind.Style style) {
        return bySizeAndStyle.get(size.ordinal() * RockKind.Style.values().length + style.ordinal());
    }

    private static int count(RockSize size) {
        return switch (size) {
            case COLOSSAL      -> 20;
            case HUGE          -> 32;
            case LARGE, MEDIUM -> 96;
            case SMALL         -> 48;
        };
    }

    // ---------- settings of one rock ----------

    /**
     * What all beds of one world have in common.
     *
     * @param layerSize factor on the thickness of layers
     * @param tilt      degrees added to the tilt of the layers
     * @param height    factor on the height of single boulders
     */
    private record World(double layerSize, double tilt, double height) { }

    private static RockSettings settings(RockSize size, RockKind.Style style, RockKind.Form form, World world,
                                         SplittableRandom random) {
        RockSettings preset = switch (style) {
            case LAYERED -> RockSettings.LAYERED;
            case WORN    -> RockSettings.WORN;
            case COLUMNS -> RockSettings.COLUMNS;
        };
        int seed = random.nextInt(SEEDS);
        if (form == FACE) return face(size, preset.withSeed(seed), style, world, random);

        boolean worn = style == RockKind.Style.WORN;
        double round = switch (style) {
            case LAYERED -> between(random, 0, .12);
            case WORN    -> between(random, .08, .22);
            case COLUMNS -> between(random, 0, .08);
        };
        double tall = 0, deep = 0, merge = 0, slant = 0;
        boolean colossal = size == RockSize.COLOSSAL;
        int faces = 9 + random.nextInt(4), count = 1;
        boolean slate = style == RockKind.Style.LAYERED;
        switch (form) {
            case BOULDER -> {
                tall = between(random, slate ? .48 : .62, slate ? .85 : 1.02) * world.height();
                deep = between(random, .65, 1.05);
            }
            case SLAB -> {
                tall = between(random, .34, .5) * world.height();
                deep = between(random, .55, .95);
                faces = 9 + random.nextInt(3);
            }
            case TALL -> {
                tall = between(random, colossal ? 1.9 : 1.45, colossal ? 2.7 : 2.1) * world.height();
                // the largest are fins as often as towers, and their tops have broken off at a slant
                deep = between(random, colossal ? .38 : .58, colossal ? .75 : .9);
                faces = 9 + random.nextInt(3);
                if (colossal) slant = between(random, .25, .55);
            }
            case BROKEN -> {
                tall = between(random, .5, 1.15) * world.height();
                deep = between(random, .55, .95);
                faces = 6 + random.nextInt(3);
                if (!worn) round = between(random, 0, .05);
                // a broad wedge: the largest have no room to stand on end
                if (colossal) tall = between(random, .5, .75);
            }
            case CLUSTER -> {
                count = colossal || size == RockSize.HUGE ? 3 + random.nextInt(2) : 2 + random.nextInt(3);
                faces = 9 + random.nextInt(4);
                tall = slate ? between(random, .68, .92) : 1;
                // next to no fillet, so that the boulders meet in a crease
                merge = between(random, .004, .012);
            }
            case FACE -> throw new AssertionError();
        }

        // the measure of a class is across the largest side of its rocks, which for a tall one is its height
        // the faces of a pillar cut its height by more than its width, which the largest make up for
        double across = size.metres * between(random, .8, 1.2) / Math.max(1, colossal ? tall * .75 : tall);
        // how large the beds and blocks are goes by the bulk of the rock rather than its width alone
        double bulk = across * (form == CLUSTER || tall == 0 ? .9 : Math.sqrt(tall));
        // a small stone has room for fewer beds and blocks than a large rock
        double coarse = size == RockSize.SMALL ? 1.3 : 1;
        RockSettings.Relief relief = jointed(style, bulk, coarse, preset.relief().tilt(), world, random);
        // a pillar's ledges add up to its taper, and deep ones would leave it a point for a top
        if (form == TALL) relief = withLedges(relief, .6);
        // fresh breaks lie at any angle and are flatter than weathered rock
        if (form == BROKEN) relief = broken(relief, between(random, 10, 35) * (random.nextBoolean() ? 1 : -1));
        return new RockSettings(form == CLUSTER ? RockSettings.Shape.CLUSTER : RockSettings.Shape.BOULDER, seed, across,
                new RockSettings.Body(slant, 0, count, merge * across, 0, 0, round, tall, deep, faces), relief);
    }

    /** A piece of wall, which is a stack of boulders against a flat back. */
    private static RockSettings face(RockSize size, RockSettings preset, RockKind.Style style, World world,
                                     SplittableRandom random) {
        RockSettings.Body b = preset.body();
        // a stack is wider than high by nearly half
        double height = size.metres * between(random, .85, 1.1) / (size == RockSize.COLOSSAL ? 1.4 : 1);
        // few large boulders, so that the wall is a few buttresses rather than a heap
        int count = (size == RockSize.COLOSSAL ? 6 : 8) + random.nextInt(4);
        double round = style == RockKind.Style.WORN ? between(random, .1, .2) : between(random, .02, .1);
        return preset.withSize(height)
                .withBody(new RockSettings.Body(0, 0, count, height * between(random, .004, .01),
                        b.back() * height / 30 * between(random, .4, 1.4), b.shift() * between(random, .7, 1.3), round,
                        0, 0, 9 + random.nextInt(4)))
                .withRelief(jointed(style, height * .65, 1, preset.relief().tilt(), world, random));
    }

    /**
     * The broken relief of a style, with all its lengths in shares of the bulk of the rock, so that a stone shows what
     * a cliff shows.
     *
     * @param bulk   metres, about the width of a boulder of the same volume
     * @param coarse factor on the size of beds and blocks
     * @param tilt   of the style's beds, in degrees
     */
    private static RockSettings.Relief jointed(RockKind.Style style, double bulk, double coarse, double tilt,
                                               World world, SplittableRandom random) {
        double bulge, ledge, bed, block, blockSize, crack;
        switch (style) {
            case LAYERED -> {
                bulge     = between(random, .008, .018);
                ledge     = between(random, .022, .036);
                bed       = between(random, .22, .34);
                block     = between(random, .025, .042);
                blockSize = between(random, .6, .85);
                crack     = between(random, .018, .03);
            }
            case WORN -> {
                bulge     = between(random, .008, .018);
                ledge     = between(random, .025, .04);
                bed       = between(random, .3, .45);
                block     = between(random, .022, .034);
                blockSize = between(random, .65, .9);
                crack     = between(random, .012, .02);
            }
            default -> {
                bulge     = between(random, .003, .009);
                ledge     = between(random, .012, .022);
                bed       = between(random, .6, 1);
                block     = between(random, .035, .052);
                blockSize = between(random, .38, .55);
                crack     = between(random, .022, .035);
            }
        }
        tilt = tilt * (random.nextBoolean() ? 1 : -1) + world.tilt() + between(random, -6, 6);
        return new RockSettings.Relief(bulge * bulk, bulk * .5, ledge * bulk, bed * bulk * coarse * world.layerSize(),
                tilt, block * bulk, blockSize * bulk * coarse, bulk * .008, crack * bulk, 0, bulk * .08,
                bulk / 30, true);
    }

    /** The same relief with ledges of this share of their height. */
    private static RockSettings.Relief withLedges(RockSettings.Relief r, double share) {
        return new RockSettings.Relief(r.bulge(), r.bulgeSize(), r.layer() * share, r.layerSize(), r.tilt(), r.block(),
                r.blockSize(), r.crackWidth(), r.crackDepth() * .7, r.grain(), r.grainSize(), r.scale(), r.jointed());
    }

    private static RockSettings.Relief broken(RockSettings.Relief r, double tilt) {
        return new RockSettings.Relief(r.bulge() * .5, r.bulgeSize(), r.layer() * .7, r.layerSize() * 1.5, tilt,
                r.block(), r.blockSize() * 1.15, r.crackWidth(), r.crackDepth(), r.grain(), r.grainSize(), r.scale(),
                true);
    }

    private static double between(SplittableRandom random, double low, double high) {
        return low + (high - low) * random.nextDouble();
    }
}
