package Ross.Modules.tree;

import Ross.Modules.made.WorkingMemory;
import Ross.Modules.texture.Painting;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** One picture of leaves as a thing that is made once and kept. */
public record LeafRecipe(Spray spray, Sort sort) implements TreeTextureRecipe {

    /** What the picture shows. */
    public enum Sort {
        /** A single {@link Spray}. */
        SPRAY,
        /** A round {@link Clump}, seen from its front. */
        ROUND,
        /** The end of a branch, growing up from the middle of the lower edge. */
        END,
        /** Whole strands that hang from the twigs of a weeping tree, see {@link Clump#strands}. Only of the leaves that it has. */
        STRAND
    }

    /** Those that there are of every spray but fronds. */
    static final List<Sort> USUAL = List.of(Sort.SPRAY, Sort.ROUND, Sort.END);
    /** The spray that there are strands of. */
    private static final Spray HANGING = Species.of(Habit.WEEPING).spray;

    public static final int TEXELS = 1024;

    private static final int SEED = 12;

    /** That one takes while it is painted. */
    private static final int MEGABYTES = 190;

    /** The first of the sprays that are whole fronds, of which there is no picture but {@link Sort#SPRAY}. */
    private static final int FRONDS = Spray.COCONUT_FROND.ordinal();

    /** The number of the picture among {@link #all}, by which shaders know it. */
    public static int layer(Spray spray, Sort sort) {
        int sorts = USUAL.size(), which = spray.ordinal();
        if (sort == Sort.STRAND) {
            if (spray != HANGING) throw new IllegalArgumentException("No strands of " + spray);
            return FRONDS * sorts + Spray.values().length - FRONDS;
        }
        return which < FRONDS ? which * sorts + sort.ordinal() : FRONDS * sorts + which - FRONDS;
    }

    /** Every picture there is, by its {@link #layer}. */
    public static List<LeafRecipe> all() {
        List<LeafRecipe> all = new ArrayList<>();
        for (Spray spray : Spray.values()) {
            for (Sort sort : USUAL) if (spray.ordinal() < FRONDS || sort == Sort.SPRAY) all.add(new LeafRecipe(spray, sort));
        }
        all.add(new LeafRecipe(HANGING, Sort.STRAND));
        return all;
    }

    /** Metres across the picture. */
    public static float metres(Spray spray, Sort sort) {
        return switch (sort) {
            case SPRAY      -> spray.metres;
            case ROUND, END -> Clump.metres(spray);
            case STRAND     -> Clump.STRANDS;
        };
    }

    @Override public String folder() { return "leaves"; }

    @Override public String id() { return spray.name().toLowerCase(Locale.ROOT) + "-" + sort.name().toLowerCase(Locale.ROOT); }

    /** To be raised whenever what is painted changes. */
    @Override public int version() { return 1; }

    @Override
    public Object settings() {
        List<Object> all = new ArrayList<>(List.of(spray, sort, SEED, TEXELS, metres(spray, sort)));
        if (spray.ordinal() >= FRONDS) all.add(PalmFrond.look(spray));
        return all;
    }

    @Override
    public TreeTexture make(BooleanSupplier cancelled) { return WorkingMemory.with(MEGABYTES, () -> painted(cancelled)); }

    private TreeTexture painted(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) return null;
        // twice as fine as it is kept, which smooths the edges
        Painting painting;
        if (sort == Sort.SPRAY) {
            painting = new Painting(2 * TEXELS, spray.metres, SEED + 100 + spray.ordinal(), false);
            spray.paint(painting);
        } else if (sort == Sort.STRAND) {
            painting = Clump.strands(spray, 2 * TEXELS, SEED + 300 + spray.ordinal());
        } else {
            boolean end = sort == Sort.END;
            painting = Clump.paint(spray, end, 2 * TEXELS, SEED + 200 + 10 * spray.ordinal() + (end ? 1 : 0));
        }
        return cancelled.getAsBoolean() ? null : LeafPacker.pack(painting);
    }
}