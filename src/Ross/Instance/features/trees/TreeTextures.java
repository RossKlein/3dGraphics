package Ross.Instance.features.trees;

import Ross.Modules.made.MadeStore;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.TexturePool;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.shaders.TreeShader;
import Ross.Modules.tree.Bark;
import Ross.Modules.tree.LeafRecipe;
import Ross.Modules.tree.Spray;
import Ross.Modules.tree.TreeTexture;

import java.util.Arrays;

/** The pictures of every bark and of all leaves, as {@link TreeShader} wants them. GL thread, but for {@link #load}. */
final class TreeTextures {

    private final BarkTextures barks = new BarkTextures();
    /** The layer is that of {@link LeafRecipe#layer}, so all are put in at once. */
    private TexturePool pictures, pictureSlopes;

    private final TreeTexture[] waiting = new TreeTexture[Spray.values().length * LeafRecipe.Sort.values().length];
    private int arrived;

    void init(GpuScope gpu) {
        barks.init(gpu);
        pictures      = gpu.own(new TexturePool(LeafRecipe.TEXELS, waiting.length), TexturePool::dispose);
        pictureSlopes = gpu.own(new TexturePool(LeafRecipe.TEXELS / 2, waiting.length), TexturePool::dispose);
    }

    /** @param shared where they are kept once made */
    void load(FeatureLoader loader, MadeStore shared) {
        barks.load(loader, shared);
        for (Spray spray : Spray.values()) {
            for (LeafRecipe.Sort sort : LeafRecipe.Sort.values()) {
                LeafRecipe recipe = new LeafRecipe(spray, sort);
                loader.load("tree:leaves-" + recipe.id(), cancelled -> shared.get(recipe, cancelled),
                        made -> upload(LeafRecipe.layer(spray, sort), made));
            }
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
        bindForShadow();
    }

    /** Only where the leaves have holes. */
    void bindForShadow() { pictures.bind(TreeShader.LEAVES); }
}
