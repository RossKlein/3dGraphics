package Ross.Instance.features.space;

import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.space.StarMap;
import Ross.Modules.view.Sequence;
import Ross.textures.TextureLoader;

/** Space as the opening flies through it, with pictures of the Earth and the stars, which {@code res/space/credits.txt} says the origin of. */
public final class SpaceFeature implements SceneFeature {

    /** Null if nobody has fetched it, see {@link StarMap}. */
    private final StarMap       stars = StarMap.open();
    private final SpaceRenderer renderer;

    public SpaceFeature(Sequence sequence) {
        renderer = new SpaceRenderer(sequence, stars);
        if (stars == null) System.out.println("[Stars] No " + StarMap.FILE + ", so the stars are made up. FetchStars gets the real ones.");
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        loader.load("space:earth", cancelled -> TextureLoader.decode("/space/earth.jpg", 3), renderer::showEarth);
        if (stars == null) return;
        int finest = StarMap.finest(loader.pictureHeight());
        for (StarMap.Strip strip : stars.strips(finest)) {
            loader.load("space:stars", cancelled -> StarMap.read(strip), blocks -> renderer.showStars(finest, strip, blocks));
        }
    }
}