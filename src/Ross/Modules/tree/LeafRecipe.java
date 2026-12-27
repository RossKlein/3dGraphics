package Ross.Modules.tree;

import Ross.Modules.texture.Painting;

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
        END
    }

    public static final int TEXELS = 1024;

    private static final int SEED = 12;

    /** The number of the picture among all there are, by which shaders know it. */
    public static int layer(Spray spray, Sort sort) { return spray.ordinal() * Sort.values().length + sort.ordinal(); }

    /** Metres across the picture. */
    public static float metres(Spray spray, Sort sort) { return sort == Sort.SPRAY ? spray.metres : Clump.metres(spray); }

    @Override public String folder() { return "leaves"; }

    @Override public String id() { return spray.name().toLowerCase(Locale.ROOT) + "-" + sort.name().toLowerCase(Locale.ROOT); }

    /** To be raised whenever what is painted changes. */
    @Override public int version() { return 1; }

    @Override public Object settings() { return List.of(spray, sort, SEED, TEXELS, metres(spray, sort)); }

    @Override
    public TreeTexture make(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) return null;
        // twice as fine as it is kept, which smooths the edges
        Painting painting;
        if (sort == Sort.SPRAY) {
            painting = new Painting(2 * TEXELS, spray.metres, SEED + 100 + spray.ordinal(), false);
            spray.paint(painting);
        } else {
            boolean end = sort == Sort.END;
            painting = Clump.paint(spray, end, 2 * TEXELS, SEED + 200 + 10 * spray.ordinal() + (end ? 1 : 0));
        }
        return cancelled.getAsBoolean() ? null : LeafPacker.pack(painting);
    }
}