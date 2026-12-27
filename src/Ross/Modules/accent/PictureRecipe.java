package Ross.Modules.accent;

import Ross.Modules.texture.Painting;
import Ross.Modules.tree.LeafPacker;
import Ross.Modules.tree.Spray;
import Ross.Modules.tree.TreeTexture;
import Ross.Modules.tree.TreeTextureRecipe;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/** A {@link Picture} as a thing that is made once and kept. */
public record PictureRecipe(Picture picture) implements TreeTextureRecipe {

    public static final int TEXELS = 512;

    @Override public String folder() { return "accents"; }

    @Override public String id() { return picture.name(); }

    @Override public int version() { return 1; }

    @Override public Object settings() { return List.of(picture.name(), picture.version(), picture.metres(), TEXELS); }

    @Override
    public TreeTexture make(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) return null;
        // twice as fine as it is kept, which smooths the edges
        Painting painting = new Painting(2 * TEXELS, picture.metres(), picture.name().hashCode(), false);
        Arrays.fill(painting.height, Spray.NOTHING);
        picture.painter().accept(painting);
        return cancelled.getAsBoolean() ? null : LeafPacker.pack(painting);
    }
}
