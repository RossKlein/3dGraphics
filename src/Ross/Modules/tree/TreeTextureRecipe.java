package Ross.Modules.tree;

import Ross.Modules.made.Recipe;
import Ross.Modules.made.TextureRecipe;
import Ross.Modules.texture.ColourTexture;
import Ross.Modules.texture.Texture;

import java.nio.ByteBuffer;

/** What the recipes for {@link TreeTexture}s have in common: how one is turned into bytes and back. */
public interface TreeTextureRecipe extends Recipe<TreeTexture> {

    /** Only for how it turns one texture into bytes and back. */
    TextureRecipe ONE = new TextureRecipe("tree", "", 0, "", cancelled -> null);

    /** A finished texture as its two images. */
    static TreeTexture of(ColourTexture made) { return new TreeTexture(texture(made, made.colour(), 4), texture(made, made.slope(), 2)); }

    /** With whatever channels there are in the first of four. */
    private static Texture texture(ColourTexture made, byte[][] levels, int channels) {
        ByteBuffer[] out = new ByteBuffer[levels.length];
        for (int level = 0; level < out.length; level++) {
            int count = levels[level].length / channels;
            out[level] = ByteBuffer.allocateDirect(count * 4);
            for (int i = 0; i < count; i++) {
                for (int c = 0; c < channels; c++) out[level].put(i * 4 + c, levels[level][i * channels + c]);
            }
        }
        return new Texture(made.texels(), made.metres(), made.maxSlope(), made.lowest(), made.highest(), out);
    }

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