package Ross.Modules.render;

import Ross.Modules.shaders.LightShader;

import static org.lwjgl.opengl.GL33.*;
import static org.lwjgl.opengl.GL45.*;

/**
 * Lights the solid world once for each pixel, after all of it is drawn ("deferred shading"). Solid things only write what they
 * are, see {@code common/surface.glsl}: their colour into the picture itself, and two more textures of the same size that are kept
 * here. Whatever a later thing covers was then never lit. Things may also light themselves and say so.
 *
 * <p>Each frame: {@link #begin}, everything solid, {@link #run}. Lives as long as the {@link Renderer}. GL thread only.
 */
final class LightPass {

    private static final int[] TARGETS = {GL_COLOR_ATTACHMENT0, GL_COLOR_ATTACHMENT1, GL_COLOR_ATTACHMENT2};

    private final LightShader    shader = new LightShader();
    private final FullscreenQuad quad   = new FullscreenQuad();
    /** The picture and its depth with the two textures beside them; 0 until needed. */
    private int target, shape, kind;

    /** Drops the textures, so that the next frame makes some of the new size. */
    void resize() {
        glDeleteFramebuffers(target);
        glDeleteTextures(shape);
        glDeleteTextures(kind);
        target = shape = kind = 0;
    }

    /** The texture with the kind of each pixel. It is there from {@link #begin} on. */
    int kinds() { return kind; }

    /** Binds what solid things draw to, which is {@code world} and the two textures. What is in it already counts as lit. */
    void begin(Framebuffer world) {
        if (target == 0) {
            shape  = texture(world, GL_RG16);
            kind   = texture(world, GL_RGBA8);
            target = glCreateFramebuffers();
            glNamedFramebufferTexture(target, TARGETS[0], world.getColorTexture(), 0);
            glNamedFramebufferTexture(target, TARGETS[1], shape, 0);
            glNamedFramebufferTexture(target, TARGETS[2], kind, 0);
            glNamedFramebufferRenderbuffer(target, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, world.getDepthBuffer());
            glNamedFramebufferDrawBuffers(target, TARGETS);
            int status = glCheckNamedFramebufferStatus(target, GL_FRAMEBUFFER);
            if (status != GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("Framebuffer incomplete: 0x" + Integer.toHexString(status));
        }
        goOn();
        glClearBufferfv(GL_COLOR, 2, new float[4]);
    }

    /** Binds it once more, after something else was drawn to. */
    void goOn() { glBindFramebuffer(GL_FRAMEBUFFER, target); }

    private static int texture(Framebuffer world, int format) {
        int texture = glCreateTextures(GL_TEXTURE_2D);
        glTextureStorage2D(texture, 1, format, world.getWidth(), world.getHeight());
        glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        return texture;
    }

    /**
     * Leaves {@code world} bound. The {@code FrameData} block has to hold the camera that it was drawn with.
     *
     * @param depth     a texture with the depth of what is in {@code world}
     * @param occlusion already run for this frame, or null if things that stand close together are not to darken each other
     * @param glossy    whether leaves shine
     */
    void run(Framebuffer world, int depth, AmbientOcclusion occlusion, boolean glossy) {
        world.bind();
        glViewport(0, 0, world.getWidth(), world.getHeight());
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        // It reads the picture that it draws to, which is allowed for a pixel's own colour after this.
        glTextureBarrier();
        glBindTextureUnit(0, world.getColorTexture());
        glBindTextureUnit(1, shape);
        glBindTextureUnit(2, kind);
        glBindTextureUnit(3, depth);
        if (occlusion != null) {
            glBindTextureUnit(4, occlusion.open());
            glBindTextureUnit(5, occlusion.nearness());
        }
        shader.startShader();
        shader.setOccluded(occlusion != null);
        shader.setGlossy(glossy);
        quad.draw();
        shader.stopShader();
        glBindTextureUnit(0, 0);
    }
}