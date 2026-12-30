package Ross.Modules.tree;

import Ross.Modules.made.Recipe;
import Ross.Modules.made.TextureRecipe;
import Ross.Modules.texture.Texture;

import java.nio.ByteBuffer;

/** What the recipes for {@link TreeTexture}s have in common: how one is turned into bytes and back. */
public interface TreeTextureRecipe extends Recipe<TreeTexture> {

    /** Only for how it turns one texture into bytes and back. */
    TextureRecipe ONE = new TextureRecipe("tree", "", 0, "", cancelled -> null);

    @Override default int bytes(TreeTexture made) { return ONE.bytes(made.colour()) + ONE.bytes(made.slope()); }

    @Override
    default void write(TreeTexture made, ByteBuffer out) {
        ONE.write(made.colour(), out);
        ONE.write(made.slope(), out);
    }

    @Override
    default TreeTexture read(ByteBuffer in) {
        Texture colour = ONE.read(in);
        return new TreeTexture(colour, ONE.read(in));
    }
}