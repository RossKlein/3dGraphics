package Ross.Modules.render;

import Ross.Modules.shaders.HidingShader;
import Ross.Modules.shaders.ShadowFillShader;
import Ross.Modules.shaders.ShadowMarkShader;

import static org.lwjgl.opengl.GL45.*;

/**
 * Where the {@link ShadowMap} is going to be looked up in this frame, so that nothing has to be drawn into it that casts only where nobody
 * looks: for every piece of eight by eight texels of each layer, how far from the sun the furthest is that needs a shadow there. That is by
 * all that is in the picture before the shadows are drawn, by the air before it, by what the {@link Panorama} shows, and by whatever features
 * mark for themselves, see {@link RenderFeature#place}. {@link Hiding#needed} goes by it.
 *
 * <p>Lives as long as the {@link Renderer}. GL thread only.
 */
public final class ShadowMarks {

    /** Metres that things may lie deeper than the marks say, for {@link #fill}: about as far apart as the lines of sight are at the end of the nearest layer. */
    private static final float SLACK = 2;

    /** Texels along a side of a piece. */
    static final int PIECE = 8;

    private static final int MARKS_UNIT = 3;    // of images, shadowMarks in shadow/marks.glsl
    private static final int LAYERS = ShadowFrame.LAYERS, LEVELS = HidingShader.LEVELS;

    private final ShadowMarkShader surfaces = ShadowMarkShader.mark(false), air = ShadowMarkShader.mark(true);
    private final ShadowMarkShader finest = ShadowMarkShader.widen(true), coarser = ShadowMarkShader.widen(false);
    private final ShadowFillShader fill = new ShadowFillShader(PIECE);
    private final int resolution, side, marks, needed;
    /** OpenGL wants one to draw, though there are no vertices to read. */
    private final int empty = glCreateVertexArrays();

    /** Whether everything is to be drawn, as somebody looks up shadows without having marked where. */
    private boolean all;

    /** @param resolution texels a side of each layer of the shadow map */
    ShadowMarks(int resolution) {
        this.resolution = resolution;
        // as many as halve evenly down to the coarsest level
        int whole = PIECE << LEVELS - 1;
        side   = (resolution + whole - 1) / whole * (whole / PIECE);
        marks  = glCreateTextures(GL_TEXTURE_2D_ARRAY);
        needed = glCreateTextures(GL_TEXTURE_2D_ARRAY);
        glTextureStorage3D(marks, 1, GL_R32UI, side, side, LAYERS);
        glTextureStorage3D(needed, LEVELS, GL_R32F, side, side, LAYERS);
        glTextureParameteri(needed, GL_TEXTURE_MIN_FILTER, GL_NEAREST_MIPMAP_NEAREST);
        glTextureParameteri(needed, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    }

    /** Forgets the last frame's marks. Until {@link #finish} shaders may add some. */
    void begin(boolean all) {
        this.all = all;
        glClearTexImage(marks, 0, GL_RED_INTEGER, GL_UNSIGNED_INT, (int[]) null);
        glBindImageTexture(MARKS_UNIT, marks, 0, true, 0, GL_READ_WRITE, GL_R32UI);
    }

    /**
     * Marks what a picture needs. The {@code FrameData} block has to hold the view that it was drawn with.
     *
     * @param depth  a texture with the depth of the solid world, as far as that is drawn
     * @param andAir whether the air before that needs shadows too
     */
    void mark(int depth, int width, int height, boolean andAir) {
        glBindTextureUnit(0, depth);
        surfaces.startShader();
        glDispatchCompute(groups(width), groups(height), 1);
        if (andAir) {
            air.startShader();
            glDispatchCompute(groups(width / ShadowMarkShader.APART + 1), groups(height / ShadowMarkShader.APART + 1), 1);
        }
        surfaces.stopShader();
        glBindTextureUnit(0, 0);
    }

    /** Makes the marks ready for {@link Hiding#needed}. */
    void finish() {
        for (int level = 0; level < LEVELS; level++) {
            glMemoryBarrier(GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT);
            ShadowMarkShader make = level == 0 ? finest : coarser;
            make.startShader();
            make.loadLevel(level);
            glBindTextureUnit(0, needed);
            glBindImageTexture(0, needed, level, true, 0, GL_WRITE_ONLY, GL_R32F);
            glDispatchCompute(groups(side >> level), groups(side >> level), LAYERS);
        }
        glMemoryBarrier(GL_TEXTURE_FETCH_BARRIER_BIT);
        coarser.stopShader();
        glBindTextureUnit(0, 0);
    }

    /**
     * Begins a layer of the shadow map, which is bound with its state set, with the depth that it is needed to in each piece. What is drawn
     * behind that is dropped before its pixels cost anything. That pays only where leaves are many texels large, in the nearest layer.
     *
     * @param deep metres that the depth of the layer spans
     */
    void fill(int layer, float deep) {
        if (all) return;
        int pieces = (resolution + PIECE - 1) / PIECE;
        glEnable(GL_PROGRAM_POINT_SIZE);
        glDepthFunc(GL_ALWAYS);
        glBindTextureUnit(0, needed);
        glBindVertexArray(empty);
        fill.startShader();
        fill.loadLayer(layer, pieces, resolution, SLACK / deep);
        glDrawArrays(GL_POINTS, 0, pieces * pieces);
        fill.stopShader();
        glBindVertexArray(0);
        glBindTextureUnit(0, 0);
        glDepthFunc(GL_LESS);
        glDisable(GL_PROGRAM_POINT_SIZE);
    }

    /** What {@link #finish} has made: a layer of the texture for each of the shadow map. */
    int needed() { return needed; }

    boolean all() { return all; }

    private static int groups(int number) { return (number + ShadowMarkShader.GROUP - 1) / ShadowMarkShader.GROUP; }
}