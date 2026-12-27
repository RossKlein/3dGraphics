package Ross.Instance.features.grass;

import Ross.Modules.grass.Grass;
import Ross.Modules.grass.GrassPictures;
import Ross.Modules.shaders.GrassShader;
import Ross.Modules.world.terrain.surface.GroundType;

import static Ross.Modules.grass.GrassPictures.*;
import static org.lwjgl.opengl.GL46C.*;

/**
 * Takes the {@link GrassPictures} once, of the very blades that stand in the world, and keeps them in one array texture:
 * colour times cover, and cover. What light falls on them is worked out when they are seen.
 */
public final class GrassViews {

    /** Samples to a texel: blades are hardly wider than one. */
    private static final int SAMPLES = 8;

    private int texture;

    /** Leaves the framebuffer, the viewport and the clear colour as they were. */
    public void init() {
        int levels = 32 - Integer.numberOfLeadingZeros(TEXELS);
        texture = glCreateTextures(GL_TEXTURE_2D_ARRAY);
        glTextureStorage3D(texture, levels, GL_RGBA8, TEXELS, TEXELS, KINDS.length * EACH);
        glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTextureParameterf(texture, GL_TEXTURE_MAX_ANISOTROPY, Math.min(8, glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY)));

        int samples = Math.min(SAMPLES, glGetInteger(GL_MAX_SAMPLES));
        int colour = glCreateRenderbuffers(), depth = glCreateRenderbuffers();
        glNamedRenderbufferStorageMultisample(colour, samples, GL_RGBA8, TEXELS, TEXELS);
        glNamedRenderbufferStorageMultisample(depth, samples, GL_DEPTH_COMPONENT24, TEXELS, TEXELS);
        int taken = glCreateFramebuffers(), kept = glCreateFramebuffers();
        glNamedFramebufferRenderbuffer(taken, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, colour);
        glNamedFramebufferRenderbuffer(taken, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
        int vao = glCreateVertexArrays(), order = glCreateBuffers();
        glNamedBufferData(order, order(), GL_STATIC_DRAW);
        glVertexArrayElementBuffer(vao, order);
        GrassShader shader = GrassShader.pictures();

        int     before  = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int[]   port    = new int[4];
        boolean culled  = glIsEnabled(GL_CULL_FACE), tested = glIsEnabled(GL_DEPTH_TEST), blended = glIsEnabled(GL_BLEND);
        glGetIntegerv(GL_VIEWPORT, port);

        glBindFramebuffer(GL_FRAMEBUFFER, taken);
        glViewport(0, 0, TEXELS, TEXELS);
        glDisable(GL_CULL_FACE);     // a blade has no back
        glDisable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
        glBindVertexArray(vao);
        shader.startShader();
        for (int i = 0; i < KINDS.length * EACH; i++) {
            Grass kind = KINDS[i / EACH];
            int   nth  = i % EACH - 1;
            double steep = nth < 0 ? Math.PI / 2 : STEEPNESS[nth / WAYS], way = 2 * Math.PI * Math.max(0, nth % WAYS) / WAYS;
            int   side = (int) Math.round(METRES / kind.apart);
            double wayX = nth < 0 ? 0 : Math.cos(way), wayZ = nth < 0 ? 0 : Math.sin(way);
            int    left = before(kind, steep, wayX), back = before(kind, steep, wayZ);
            int    wide = left + 1 + before(kind, steep, -wayX), long_ = back + 1 + before(kind, steep, -wayZ);
            shader.loadPicture(kind, side, steep, way, on(kind));
            shader.loadFields(-left, -back, wide, long_);
            glClearBufferfv(GL_COLOR, 0, new float[4]);
            glClearBufferfv(GL_DEPTH, 0, new float[] {1});
            glDrawElementsInstanced(GL_TRIANGLES, 6 * (GrassShader.ROWS - 1) * kind.blades, GL_UNSIGNED_SHORT, 0, wide * long_ * side * side);
            glNamedFramebufferTextureLayer(kept, GL_COLOR_ATTACHMENT0, texture, 0, i);
            glBlitNamedFramebuffer(taken, kept, 0, 0, TEXELS, TEXELS, 0, 0, TEXELS, TEXELS, GL_COLOR_BUFFER_BIT, GL_NEAREST);
        }
        shader.exit();
        glBindVertexArray(0);
        glBindFramebuffer(GL_FRAMEBUFFER, before);
        glViewport(port[0], port[1], port[2], port[3]);
        if (culled)  glEnable(GL_CULL_FACE);
        if (!tested) glDisable(GL_DEPTH_TEST);
        if (blended) glEnable(GL_BLEND);
        glGenerateTextureMipmap(texture);

        glDeleteFramebuffers(taken);
        glDeleteFramebuffers(kept);
        glDeleteRenderbuffers(colour);
        glDeleteRenderbuffers(depth);
        glDeleteVertexArrays(vao);
        glDeleteBuffers(order);
    }

    /** The ground that a kind mostly stands on, whose colour its blades take on at their foot. */
    private static GroundType on(Grass kind) {
        return switch (kind) {
            case SHADE -> GroundType.LIGHT_CANOPY;
            case COAST -> GroundType.DUNES;
            case DRY   -> GroundType.DRY_SCRUB;
            default    -> GroundType.GRASSLAND;
        };
    }

    /** All rows of one blade after the other. */
    private static short[] order() {
        int blades = 0;
        for (Grass kind : KINDS) blades = Math.max(blades, kind.blades);
        short[] out = new short[6 * (GrassShader.ROWS - 1) * blades];
        int     n   = 0;
        for (int blade = 0; blade < blades; blade++) {
            for (int row = 1; row < GrassShader.ROWS; row++) {
                int b = 2 * (blade * GrassShader.ROWS + row), a = b - 2;
                for (int corner : new int[] {a, a + 1, b, b, a + 1, b + 1}) out[n++] = (short) corner;
            }
        }
        return out;
    }

    public void bind(int unit) { glBindTextureUnit(unit, texture); }

    public void dispose() { glDeleteTextures(texture); }
}