package Ross.Instance.features.trees;

import Ross.Modules.made.MadeStore;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.TexturePool;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.shaders.TreeShader;
import Ross.Modules.tree.Bark;
import Ross.Modules.tree.LeafRecipe;
import Ross.Modules.tree.TreeTexture;

import java.util.Arrays;
import java.util.List;

import static org.lwjgl.opengl.GL45.*;

/** The pictures of every bark and of all leaves, as {@link TreeShader} wants them. GL thread, but for {@link #load}. */
final class TreeTextures {

    private final BarkTextures barks = new BarkTextures();
    /** The layer is that of {@link LeafRecipe#layer}, so all are put in at once. */
    private TexturePool pictures, pictureSlopes;

    private final List<LeafRecipe> recipes = LeafRecipe.all();
    private final TreeTexture[]    waiting = new TreeTexture[recipes.size()];
    private int arrived;
    /** See {@link SunSpots}; 0 until it is there. */
    private int sunSpots;

    void init(GpuScope gpu) {
        barks.init(gpu);
        pictures      = gpu.own(new TexturePool(LeafRecipe.TEXELS, waiting.length), TexturePool::dispose);
        pictureSlopes = gpu.own(new TexturePool(LeafRecipe.TEXELS / 2, waiting.length), TexturePool::dispose);
        gpu.own(this, textures -> glDeleteTextures(textures.sunSpots));
    }

    /** @param shared where they are kept once made */
    void load(FeatureLoader loader, MadeStore shared) {
        barks.load(loader, shared);
        loader.load("tree:sun-spots", cancelled -> SunSpots.paint(), made -> { if (made != null) sunSpots = SunSpots.upload(made); });
        for (LeafRecipe recipe : recipes) {
            loader.load("tree:leaves-" + recipe.id(), cancelled -> shared.get(recipe, cancelled),
                    made -> upload(LeafRecipe.layer(recipe.spray(), recipe.sort()), made));
        }
    }

    private void upload(int layer, TreeTexture made) {
        if (made == null) return;
        waiting[layer] = made;
        if (++arrived < waiting.length) return;
        for (TreeTexture one : waiting) {
            pictures.add(one.colour().levels());
            pictureSlopes.add(one.slope().levels());
        }
        Arrays.fill(waiting, null);
    }

    int layer(Bark bark) { return bark.ordinal(); }

    void bind() {
        barks.bind(TreeShader.BARKS, TreeShader.BARK_SLOPES);
        pictureSlopes.bind(TreeShader.LEAF_SLOPES);
        pictures.bind(TreeShader.LEAVES);
    }

    /** Only where the leaves have holes, and where the sun gets through a crown. */
    void bindForShadow() {
        pictures.bind(TreeShader.LEAVES);
        glBindTextureUnit(TreeShader.SUN_SPOTS, sunSpots);
    }
}
