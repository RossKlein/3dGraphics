package Ross.Modules.render;

import java.nio.ByteBuffer;
import static org.lwjgl.opengl.GL33.*;
import static org.lwjgl.opengl.GL43.glCopyImageSubData;
import static org.lwjgl.opengl.GL45.*;

/**
 * Offscreen OpenGL framebuffer with one color texture and a depth renderbuffer.
 *
 * The color texture is sampled by {@link PostProcessChain} and its passes. A shader may not read the depth buffer it is
 * drawing with, so {@link #copyDepth} provides a copy of it, and {@link #copySmaller} one of the picture.
 *
 * Must be created on the GL thread.
 */
final class Framebuffer implements RenderTarget {

    private final int fboId;
    private final int colorTexture;
    private final int depthRenderbuffer;
    private final int width;
    private final int height;
    private int depthCopy;   // 0 until first asked for, since most framebuffers never are, as are these two
    private int smaller, smallerTarget;

    /** Levels of the smaller copy. */
    private static final int LEVELS = 4;

    /**
     * With floating point numbers, which hold light brighter than white for {@link EyeAdaptation} to map to the screen, and
     * have fine steps in the dark. Twice the size of ten bits to a colour.
     */
    Framebuffer(int width, int height) { this(width, height, GL_RGBA16F); }

    /** @param format GL's name for how the color texture is stored */
    Framebuffer(int width, int height, int format) {
        this.width  = width;
        this.height = height;

        fboId = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fboId);

        // Color attachment — sampled by post-process passes
        colorTexture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, colorTexture);
        glTexImage2D(GL_TEXTURE_2D, 0, format, width, height, 0,
                     GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                               GL_TEXTURE_2D, colorTexture, 0);
        glBindTexture(GL_TEXTURE_2D, 0);

        // Depth attachment
        depthRenderbuffer = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, depthRenderbuffer);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, width, height);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT,
                                  GL_RENDERBUFFER, depthRenderbuffer);
        glBindRenderbuffer(GL_RENDERBUFFER, 0);

        int status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
        if (status != GL_FRAMEBUFFER_COMPLETE)
            throw new RuntimeException("Framebuffer incomplete (" + width + "x" + height
                                       + "): status=0x" + Integer.toHexString(status));

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    @Override public void bind()   { glBindFramebuffer(GL_FRAMEBUFFER, fboId); }
    @Override public void unbind() { glBindFramebuffer(GL_FRAMEBUFFER, 0); }
    @Override public int getWidth()  { return width; }
    @Override public int getHeight() { return height; }

    /** GL texture ID of the color attachment — pass to post-process shaders. */
    int getColorTexture() { return colorTexture; }

    /** GL renderbuffer ID of the depth, for another framebuffer that is to share it. */
    int getDepthBuffer() { return depthRenderbuffer; }

    /**
     * Copies the depth buffer as it is now into a texture and returns that texture's ID. The texture is the same every
     * call.
     */
    int copyDepth() {
        if (depthCopy == 0) depthCopy = createDepthTexture();
        glCopyImageSubData(depthRenderbuffer, GL_RENDERBUFFER, 0, 0, 0, 0,
                           depthCopy, GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
        return depthCopy;
    }

    /**
     * Copies the picture as it is now into a texture half as wide and high, whose further levels are ever smaller, and returns that
     * texture's ID. The texture is the same every call. Leaves the bound framebuffer as it is.
     */
    int copySmaller() {
        int w = Math.max(width / 2, 1), h = Math.max(height / 2, 1);
        if (smaller == 0) {
            smaller = glCreateTextures(GL_TEXTURE_2D);
            glTextureStorage2D(smaller, Math.min(LEVELS, 32 - Integer.numberOfLeadingZeros(Math.max(w, h))), GL_R11F_G11F_B10F, w, h);
            glTextureParameteri(smaller, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
            glTextureParameteri(smaller, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTextureParameteri(smaller, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTextureParameteri(smaller, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            smallerTarget = glCreateFramebuffers();
            glNamedFramebufferTexture(smallerTarget, GL_COLOR_ATTACHMENT0, smaller, 0);
        }
        glBlitNamedFramebuffer(fboId, smallerTarget, 0, 0, width, height, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_LINEAR);
        glGenerateTextureMipmap(smaller);
        return smaller;
    }

    private int createDepthTexture() {
        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        // The renderbuffer's format, which a raw copy requires.
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, width, height, 0,
                     GL_DEPTH_COMPONENT, GL_UNSIGNED_INT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_NONE);
        glBindTexture(GL_TEXTURE_2D, 0);
        return texture;
    }

    void dispose() {
        glDeleteFramebuffers(fboId);
        glDeleteTextures(colorTexture);
        glDeleteTextures(depthCopy);   // ignores 0, as do these
        glDeleteTextures(smaller);
        glDeleteFramebuffers(smallerTarget);
        glDeleteRenderbuffers(depthRenderbuffer);
    }
}
