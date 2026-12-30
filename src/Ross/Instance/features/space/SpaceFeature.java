package Ross.Instance.features.space;

import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.space.Body;
import Ross.Modules.space.NeptunePainter;
import Ross.Modules.space.StarMap;
import Ross.Modules.texture.ColourBlocks;
import Ross.Modules.view.Sequence;
import Ross.textures.TextureLoader;

import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;

/** Space as the opening flies through it, with pictures of the sun, the planets and the stars, which {@code res/space/credits.txt} says the origin of. */
public final class SpaceFeature implements SceneFeature {

    /** Null if nobody has fetched it, see {@link StarMap}. */
    private final StarMap       stars = StarMap.open();
    private final SpaceRenderer renderer;

    public SpaceFeature(Sequence sequence) {
        renderer = new SpaceRenderer(sequence, stars);
        if (stars == null) System.out.println("[Stars] No " + StarMap.FILE + ", so there are no stars. FetchStars gets them.");
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        loader.load("space:earth", cancelled -> TextureLoader.decode("/space/earth.jpg", 3), map -> renderer.show(Body.EARTH, map));
        loader.load("space:jupiter", cancelled -> TextureLoader.decode("/space/jupiter.jpg", 3), map -> renderer.show(Body.JUPITER, map));
        loader.load("space:neptune", cancelled -> neptune(), map -> renderer.show(Body.NEPTUNE, map));
        loader.load("space:mars", cancelled -> packed("/space/mars.jpg"), map -> renderer.show(Body.MARS, map));
        loader.load("space:sun", cancelled -> packed("/space/sun.jpg"), map -> renderer.show(Body.SUN, map));
        loader.load("space:moon", cancelled -> packed("/space/moon.jpg"), map -> renderer.show(Body.MOON, map));
        if (stars == null) return;
        int finest = StarMap.finest(loader.pictureHeight());
        for (StarMap.Strip strip : stars.strips(finest)) {
            loader.load("space:stars", cancelled -> StarMap.read(strip), blocks -> renderer.showStars(finest, strip, blocks));
        }
    }

    static TextureLoader.Image neptune() {
        ByteBuffer pixels = BufferUtils.createByteBuffer(NeptunePainter.WIDTH * NeptunePainter.HEIGHT * 3);
        NeptunePainter.paint(pixels);
        return new TextureLoader.Image(pixels, NeptunePainter.WIDTH, NeptunePainter.HEIGHT, 3);
    }

    static ColourBlocks packed(String path) {
        return TextureLoader.decoded(path, 3, image -> ColourBlocks.of(image.pixels(), image.width(), image.height()));
    }
}