package Ross.Instance.features.trees;

import Ross.Modules.made.MadeStore;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.TexturePool;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.tree.Bark;
import Ross.Modules.tree.BarkRecipe;
import Ross.Modules.tree.TreeTexture;

import java.util.Arrays;

/** The pictures of every bark; the layer is the bark's ordinal. GL thread, but for {@link #load}. */
public final class BarkTextures {

    private TexturePool colours, slopes;

    /** They go in all at once, in order. */
    private final TreeTexture[] waiting = new TreeTexture[Bark.values().length];
    private int arrived;

    public void init(GpuScope gpu) {
        colours = gpu.own(new TexturePool(BarkRecipe.TEXELS, waiting.length), TexturePool::dispose);
        slopes  = gpu.own(new TexturePool(BarkRecipe.TEXELS, waiting.length), TexturePool::dispose);
    }

    /** @param shared where they are kept once made */
    public void load(FeatureLoader loader, MadeStore shared) {
        for (Bark bark : Bark.values()) {
            loader.load("tree:bark-" + bark, cancelled -> shared.get(new BarkRecipe(bark), cancelled), made -> upload(bark.ordinal(), made));
        }
    }

    private void upload(int layer, TreeTexture made) {
        if (made == null) return;
        waiting[layer] = made;
        if (++arrived < waiting.length) return;
        for (TreeTexture one : waiting) {
            colours.add(one.colour().levels());
            slopes.add(one.slope().levels());
        }
        Arrays.fill(waiting, null);
    }

    /** Binds the colours to one texture unit and the slopes to another. */
    public void bind(int colourUnit, int slopeUnit) {
        colours.bind(colourUnit);
        slopes.bind(slopeUnit);
    }
}
