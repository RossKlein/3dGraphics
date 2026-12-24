package Ross.Modules.rock;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import static Ross.Modules.rock.RockKind.Form.BOULDER;
import static Ross.Modules.rock.RockKind.Form.BROKEN;
import static Ross.Modules.rock.RockKind.Form.CLUSTER;
import static Ross.Modules.rock.RockKind.Form.FACE;
import static Ross.Modules.rock.RockKind.Form.PLATE;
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

    /** Plates among the largest rocks of each style. */
    private static final int PLATES = 2;

    private final RockCharacter        character;
    private final List<RockKind>       kinds;
    private final List<List<RockKind>> bySizeAndStyle;

    public RockCatalog(long seed) {
        character = RockCharacter.of(seed);
        SplittableRandom random = new SplittableRandom(seed);
        World world = new World(between(random, .8, 1.25), between(random, -6, 6), between(random, .9, 1.1));

        // the largest rocks draw from a stream of their own, so that the others do not depend on them
        SplittableRandom largest = new SplittableRandom(~seed);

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
                    // every style's stretches of a mountain need plates, two of them each
                    boolean plate = size == RockSize.COLOSSAL && i < PLATES;
                    RockKind.Form form = plate ? PLATE : forms[i % forms.length];
                    RockKind kind = new RockKind(all.size(), size, style, form,
                            plate ? plate(largest.nextInt(SEEDS))
                                    : settings(size, style, form, world, size == RockSize.COLOSSAL ? largest : random));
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
            case WORN    -> between(random, .25, .45);
            case COLUMNS -> between(random, .03, .18);
        };
        double tall = 0, deep = 0, merge = 0;
        int faces = 7 + random.nextInt(6), count = 1;
        switch (form) {
            case BOULDER -> {
                tall = between(random, .62, 1.02) * world.height();
                deep = between(random, .65, 1.05);
            }
            case SLAB -> {
                tall = between(random, .34, .5) * world.height();
                deep = between(random, .55, .95);
                faces = 7 + random.nextInt(4);
            }
            case TALL -> {
                tall = between(random, 1.45, 2.1) * world.height();
                deep = between(random, .58, .9);
                faces = 8 + random.nextInt(4);
            }
            case BROKEN -> {
                tall = between(random, .5, 1.15) * world.height();
                deep = between(random, .55, .95);
                faces = 6 + random.nextInt(3);
                if (!worn) round = between(random, 0, .05);
            }
            case CLUSTER -> {
                count = size == RockSize.COLOSSAL || size == RockSize.HUGE ? 3 + random.nextInt(3)
                        : 2 + random.nextInt(4);
                faces = 7 + random.nextInt(5);
                // next to no fillet, so that the boulders meet in a crease
                merge = between(random, .004, .012);
            }
            case FACE, PLATE -> throw new AssertionError();
        }

        // the measure of a class is across the largest side of its rocks, which for a tall one is its height
        double across = size.metres * between(random, .8, 1.2) / Math.max(1, tall);
        // how large the beds and blocks are goes by the bulk of the rock rather than its width alone
        double bulk = across * (tall > 0 ? Math.sqrt(tall) : .9);
        // a small stone has room for fewer beds and blocks than a large rock
        double coarse = size == RockSize.SMALL ? 1.3 : 1;
        RockSettings.Relief relief = jointed(style, bulk, coarse, preset.relief().tilt(), world, random);
        // fresh breaks lie at any angle and are flatter than weathered rock
        if (form == BROKEN) relief = broken(relief, between(random, 10, 35) * (random.nextBoolean() ? 1 : -1));
        return new RockSettings(form == CLUSTER ? RockSettings.Shape.CLUSTER : RockSettings.Shape.BOULDER, seed, across,
                new RockSettings.Body(0, 0, count, merge * across, 0, 0, round, tall, deep, faces), relief);
    }

    /**
     * A plate of a mountain side, see {@link PlateShape}. All have the same level beds of slate whatever their style, as
     * they are laid side by side and turned to the slope as they are placed.
     */
    private static RockSettings plate(int seed) {
        return new RockSettings(RockSettings.Shape.PLATE, seed, 104,
                new RockSettings.Body(0, 0, 0, 0, 0, 0, 0, .8, 0, 0),
                new RockSettings.Relief(0, 1, 2.9, 10, 0, 1.6, 25, 2.6, 2.6, 0, 1, 1, true));
    }

    /** A piece of wall, which is a stack of boulders against a flat back. */
    private static RockSettings face(RockSize size, RockSettings preset, RockKind.Style style, World world,
                                     SplittableRandom random) {
        RockSettings.Body b = preset.body();
        // a stack is wider than high by nearly half, which the largest class has no room for at full height
        double height = between(random, 30, 40) * (size == RockSize.COLOSSAL ? size.metres / RockSize.HUGE.metres / 1.4 : 1);
        int count = Math.max(6, b.count() + random.nextInt(7) - 3);
        double round = style == RockKind.Style.WORN ? between(random, .3, .45) : between(random, .03, .15);
        // the preset's wall is 30 m high; a much larger one has to stand back and lie further off level to match
        double larger = size == RockSize.COLOSSAL ? height / preset.size() : 1;
        return preset.withSize(height)
                .withBody(new RockSettings.Body(0, 0, count, height * between(random, .008, .02),
                        b.back() * larger * between(random, .4, 1.4), b.shift() * larger * between(random, .7, 1.3),
                        round, 0, 0, 8 + random.nextInt(4)))
                .withRelief(jointed(style, height * .7, 1, preset.relief().tilt(), world, random));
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
                bulge     = between(random, .008, .022);
                ledge     = between(random, .026, .045);
                bed       = between(random, .17, .3);
                block     = between(random, .03, .05);
                blockSize = between(random, .42, .65);
                crack     = between(random, .012, .022);
            }
            case WORN -> {
                bulge     = between(random, .025, .045);
                ledge     = between(random, .03, .048);
                bed       = between(random, .2, .32);
                block     = between(random, .012, .022);
                blockSize = between(random, .55, .75);
                crack     = between(random, .01, .018);
            }
            default -> {
                bulge     = between(random, .006, .018);
                ledge     = between(random, .008, .018);
                bed       = between(random, .7, 1.2);
                block     = between(random, .035, .055);
                blockSize = between(random, .24, .36);
                crack     = between(random, .016, .028);
            }
        }
        tilt = tilt * (random.nextBoolean() ? 1 : -1) + world.tilt() + between(random, -4, 4);
        return new RockSettings.Relief(bulge * bulk, bulk * .5, ledge * bulk, bed * bulk * coarse * world.layerSize(),
                tilt, block * bulk, blockSize * bulk * coarse, bulk * .008, crack * bulk, bulk * .002, bulk * .08,
                bulk / 30, true);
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
