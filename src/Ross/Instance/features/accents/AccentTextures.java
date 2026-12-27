package Ross.Instance.features.accents;

import Ross.Instance.features.trees.BarkTextures;
import Ross.Modules.accent.Accents;
import Ross.Modules.accent.Picture;
import Ross.Modules.accent.PictureRecipe;
import Ross.Modules.made.MadeStore;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.TexturePool;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.shaders.AccentShader;
import Ross.Modules.tree.TreeTexture;

import java.util.Arrays;

/** The pictures of the {@link Accents} and the barks of the trees, as {@link AccentShader} wants them. GL thread, but for {@link #load}. */
final class AccentTextures {

    private final BarkTextures  barks   = new BarkTextures();
    /** The layer is the picture's place in {@link Accents#PICTURES}, so all are put in at once. */
    private final TreeTexture[] waiting = new TreeTexture[Accents.PICTURES.size()];
    private TexturePool pictures, slopes;
    private int         arrived;

    void init(GpuScope gpu) {
        barks.init(gpu);
        pictures = gpu.own(new TexturePool(PictureRecipe.TEXELS, waiting.length), TexturePool::dispose);
        slopes   = gpu.own(new TexturePool(PictureRecipe.TEXELS / 2, waiting.length), TexturePool::dispose);
    }

    /** @param shared where they are kept once made */
    void load(FeatureLoader loader, MadeStore shared) {
        barks.load(loader, shared);
        for (int i = 0; i < waiting.length; i++) {
            int     layer = i;
            Picture one   = Accents.PICTURES.get(i);
            loader.load("accent:picture-" + one.name(), cancelled -> shared.get(new PictureRecipe(one), cancelled), made -> upload(layer, made));
        }
    }

    private void upload(int layer, TreeTexture made) {
        if (made == null) return;
        waiting[layer] = made;
        if (++arrived < waiting.length) return;
        for (TreeTexture one : waiting) {
            pictures.add(one.colour().levels());
            slopes.add(one.slope().levels());
        }
        Arrays.fill(waiting, null);
    }

    void bind() {
        barks.bind(AccentShader.BARKS, AccentShader.BARK_SLOPES);
        slopes.bind(AccentShader.PICTURE_SLOPES);
        bindForShadow();
    }

    /** Only where the pictures have holes. */
    void bindForShadow() { pictures.bind(AccentShader.PICTURES); }
}
