package Ross.Modules.accent;

import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.world.terrain.region.Biome;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * One kind of thing that dresses the land between grass and trees: a bush, a bramble, a patch of moss, a fallen trunk. It is
 * told how it is built in the metres of life, and drawn as much larger as grass and trees are, see {@link Sort#scale}.
 *
 * @param title    what it is called on screen
 * @param damp     on which ground it grows
 * @param warmth   where it is how warm
 * @param across   metres of life across, about
 * @param high     metres of life high, about
 * @param biomes   where it grows
 * @param place    where there
 * @param maker    builds one of its variants, another for every seed
 */
public record Accent(String title, Sort sort, Damp damp, Warmth warmth, double across, double high, Set<Biome> biomes,
                     Place place, OnSand onSand, Consumer<Maker> maker) {

    /** The gallery has them in this order, the lowest before the others. */
    public enum Sort {
        MOSS       ("Moss",        3.0),
        UNDERGROWTH("Undergrowth", 3.6),
        DEADWOOD   ("Dead wood",   2.2),
        THICKET    ("Low thicket", 4.0),
        DRY        ("Dry shrub",   4.0),
        BUSH       ("Big bush",    4.0);

        public final String title;
        /** Times life size. Grass is some four times as large as in life and trees are twice, and these stand between them. */
        public final double scale;

        Sort(String title, double scale) {
            this.title = title;
            this.scale = scale;
        }
    }

    public enum Damp {
        DRY, WET, ANY;

        public boolean grows(boolean wet) { return this == ANY || (this == WET) == wet; }
    }

    public enum Warmth {
        COOL("cool"), MILD("mild"), HOT("hot"), ANY("cool to hot");

        public final String title;

        Warmth(String title) { this.title = title; }
    }

    public enum Place {
        ANYWHERE,
        /** Washed up by the sea, and lying along the beach. */
        STRAND,
        /** Next to streams and ponds, but in swamp anywhere. */
        WATERSIDE,
        /** Bent by the wind, all of them the same way. */
        WINDY
    }

    /** Whether it stands on the open sand and gravel of beaches and dunes. What does not may still stand there in patches of grass. */
    public enum OnSand {
        NEVER,
        ANYWHERE,
        /** Only now and then, and not near the sea. */
        SELDOM_FAR_BACK,
        /** On beaches of gravel, not on sand. */
        ON_GRAVEL
    }

    /** How many different ones there are of each. */
    public static final int VARIANTS = 3;

    static Accent of(String title, Sort sort, Damp damp, Warmth warmth, double across, double high, Consumer<Maker> maker,
                     Biome first, Biome... others) {
        return new Accent(title, sort, damp, warmth, across, high, Set.copyOf(EnumSet.of(first, others)), Place.ANYWHERE, OnSand.NEVER, maker);
    }

    /** The same kind, but only in such places. */
    Accent only(Place place) { return new Accent(title, sort, damp, warmth, across, high, biomes, place, onSand, maker); }

    /** The same kind, but also on open sand. */
    Accent sand(OnSand onSand) { return new Accent(title, sort, damp, warmth, across, high, biomes, place, onSand, maker); }

    /** Metres across, about, as it is drawn. */
    public double metres() { return across * sort.scale; }

    /** @param variant from 0 to {@link #VARIANTS}, that left out */
    public ScatterModel build(int variant) {
        Maker with = new Maker(sort.scale, variant, 31L * title.hashCode() + 7919L * variant);
        maker.accept(with);
        return with.model();
    }
}
