package Ross.Instance.features.space;

import Ross.Modules.render.FullscreenQuad;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.SpaceShader;
import Ross.Modules.space.Body;
import Ross.Modules.space.Globe;
import Ross.Modules.space.SpacePath;
import Ross.Modules.space.StarMap;
import Ross.Modules.texture.ColourBlocks;
import Ross.Modules.tree.V;
import Ross.Modules.view.Sequence;
import Ross.textures.TextureLoader;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;

import static org.lwjgl.opengl.GL46.*;

/**
 * The stars, and the sun and planets before them, from where {@link SpacePath} has the camera. Each of those is a ball that the shader works
 * out for each pixel, with the depth that it has there, so that rocks may be before it and behind it.
 */
public final class SpaceRenderer implements RenderFeature {

    /**
     * How many times larger the stars are seen by the end, to tune. They would not move at all, however fast one flies, but this has the
     * whole picture drift by a little.
     */
    private static final double STARS_GROW = 1.3;

    private final Sequence sequence;
    private final StarMap  map;
    private final Body[]   farthestFirst = Body.values();
    /** The textures that the bodies are painted with. */
    private final Map<Body, Integer> maps = new EnumMap<>(Body.class);

    private SpaceShader    stars, bodies;
    private FullscreenQuad quad;
    private GpuScope       gpu;
    private int            sky;

    /** @param map of the stars, or null for a black sky */
    public SpaceRenderer(Sequence sequence, StarMap map) {
        this.sequence = sequence;
        this.map      = map;
    }

    @Override public RenderStage stage() { return RenderStage.BACKGROUND; }

    @Override
    public void init(GpuScope gpu) {
        stars  = gpu.own(SpaceShader.stars(), SpaceShader::exit);
        bodies = gpu.own(SpaceShader.bodies(), SpaceShader::exit);
        quad   = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
        this.gpu = gpu;
    }

    /** For a map of all directions. */
    private static void smooth(int texture) {
        glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        // It is seen at a slant near the edge of a ball, and is drawn out near its poles.
        glTextureParameterf(texture, GL_TEXTURE_MAX_ANISOTROPY, Math.min(8, glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY)));
    }

    /** A part of the map of the stars. GL thread, each once, before the first frame. @param finest level of the map that there is going to be */
    void showStars(int finest, StarMap.Strip strip, ByteBuffer blocks) {
        if (sky == 0) {
            sky = gpu.own(glCreateTextures(GL_TEXTURE_2D), id -> glDeleteTextures(id));
            glTextureStorage2D(sky, map.levels() - finest, GL_COMPRESSED_RGB_BPTC_UNSIGNED_FLOAT, map.width >> finest, map.height >> finest);
            smooth(sky);
        }
        glCompressedTextureSubImage2D(sky, strip.level() - finest, 0, strip.top(), strip.width(), strip.height(), GL_COMPRESSED_RGB_BPTC_UNSIGNED_FLOAT, blocks);
    }

    private int newMap(Body body) {
        int texture = gpu.own(glCreateTextures(GL_TEXTURE_2D), id -> glDeleteTextures(id));
        maps.put(body, texture);
        smooth(texture);
        return texture;
    }

    /**
     * GL thread, once for each body, before the first frame.
     *
     * @param map of all of it, from 180 degrees west to 180 east and from the north pole to the south pole
     */
    void show(Body body, TextureLoader.Image map) {
        int texture = newMap(body), levels = 32 - Integer.numberOfLeadingZeros(Math.max(map.width(), map.height()));
        // Read as light, so that it is smoothed as that.
        glTextureStorage2D(texture, levels, GL_SRGB8, map.width(), map.height());
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTextureSubImage2D(texture, 0, 0, 0, map.width(), map.height(), GL_RGB, GL_UNSIGNED_BYTE, map.pixels());
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glGenerateTextureMipmap(texture);
    }

    /** As the other, for large maps. */
    void show(Body body, ColourBlocks map) {
        int texture = newMap(body);
        glTextureStorage2D(texture, map.levels().length, GL_COMPRESSED_SRGB_ALPHA_BPTC_UNORM, map.width(), map.height());
        for (int i = 0; i < map.levels().length; i++) {
            glCompressedTextureSubImage2D(texture, i, 0, 0, map.width() >> i, map.height() >> i, GL_COMPRESSED_SRGB_ALPHA_BPTC_UNORM, map.levels()[i]);
        }
    }

    /** Evenly, as the eye sees it. */
    @Override public float skyZoom() { return (float) Math.pow(STARS_GROW, sequence.shown() / sequence.length()); }

    @Override
    public void draw(RenderFrame frame) {
        if (map == null) {
            glClearBufferfv(GL_COLOR, 0, new float[] {0, 0, 0, 1});
        } else {
            stars.startShader();
            stars.loadZoom(skyZoom());
            stars.loadGlobe(Globe.SKY);
            glBindTextureUnit(0, sky);
            quad.draw();
        }

        V eye = SpacePath.eye(sequence.shown());
        Arrays.sort(farthestFirst, Comparator.comparingDouble(body -> -body.place().to(eye)));
        // As for what is seen through, for a smooth edge, but with an alpha of its own. The farthest come first, so each has the last word on the depth.
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_ONE, GL_SRC1_COLOR, GL_ONE, GL_ZERO);
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_ALWAYS);
        bodies.startShader();
        for (Body body : farthestFirst) {
            V      way  = body.place().minus(eye);
            double away = way.length() / body.radius;
            V      sun  = Body.SUN.place().minus(body.place()).times(1 / body.radius);
            bodies.loadGlobe(Globe.of(body));
            glBindTextureUnit(0, maps.get(body));
            if (body != Body.MOON) {
                glDepthMask(false);
                bodies.loadBody(way.unit(), away, sun, body, true);
                quad.draw();
            }
            glDepthMask(true);
            bodies.loadBody(way.unit(), away, sun, body, false);
            quad.draw();
        }
        bodies.stopShader();
        glBindTextureUnit(0, 0);
        glDisable(GL_BLEND);
        glDepthFunc(GL_LESS);
        glDepthMask(false);
        glDisable(GL_DEPTH_TEST);
    }
}
