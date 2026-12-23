package Ross.Modules.render;

import static org.lwjgl.opengl.GL33.*;

import java.util.List;

/**
 * Drives the post-processing pipeline between the world FBO and the screen.
 *
 * Pipeline (called from {@link Renderer#draw}):
 *
 *   worldFBO color texture
 *         ↓
 *   pass[0] → ping FBO
 *         ↓
 *   pass[1] → pong FBO
 *         ↓
 *      ...
 *         ↓
 *   pass[n-1] → screen
 *
 * With zero passes: world FBO is blitted directly to screen via a passthrough
 * fullscreen quad (no glBlitFramebuffer — stays consistent with the shader path
 * and avoids format/size constraints).
 *
 * Must be created on the GL thread.
 */
final class PostProcessChain {

    // Ping-pong FBOs for multi-pass chains — lazily created when the first
    // multi-pass chain runs, recreated after a resize.
    private Framebuffer[] pingPong = null;

    // Passthrough blit shader + the quad it is drawn on
    private final int            blitShader;
    private final FullscreenQuad quad;

    PostProcessChain() {
        blitShader = buildBlitShader();
        quad       = new FullscreenQuad();
    }

    // ---- Resize ------------------------------------------------------------

    /** Drops the ping-pong buffers, so that the next run that needs them makes them at the screen's new size. */
    void resize() {
        if (pingPong != null) {
            for (Framebuffer fb : pingPong) fb.dispose();
            pingPong = null;
        }
    }

    // ---- Per-frame ---------------------------------------------------------

    /**
     * Run the chain. Called from the GL thread after the world has been
     * rendered into {@code world} and before the UI is drawn.
     *
     * Leaves the screen bound, with depth test and blending off.
     */
    void run(Framebuffer world, List<PostProcessPass> passes, ScreenTarget screen) {
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);

        if (passes.isEmpty()) {
            // Fast path: blit world FBO straight to screen
            bind(screen);
            blit(world.getColorTexture());
            return;
        }

        if (passes.size() > 1) ensurePingPong(screen.getWidth(), screen.getHeight());

        int inputTex = world.getColorTexture();
        for (int i = 0; i < passes.size(); i++) {
            boolean lastPass = (i == passes.size() - 1);
            if (lastPass) {
                bind(screen);
                passes.get(i).run(inputTex, screen);
            } else {
                Framebuffer out = pingPong[i % 2];
                bind(out);
                glClear(GL_COLOR_BUFFER_BIT);
                passes.get(i).run(inputTex, out);
                inputTex = out.getColorTexture();
            }
        }
    }

    // ---- Helpers -----------------------------------------------------------

    private static void bind(RenderTarget target) {
        target.bind();
        glViewport(0, 0, target.getWidth(), target.getHeight());
    }

    /** Draw a fullscreen quad textured with the given GL texture ID. */
    private void blit(int texture) {
        glUseProgram(blitShader);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        quad.draw();
        glUseProgram(0);
    }

    private void ensurePingPong(int width, int height) {
        if (pingPong == null) {
            pingPong = new Framebuffer[]{
                new Framebuffer(width, height),
                new Framebuffer(width, height)
            };
        }
    }

    // ---- GL resource creation ----------------------------------------------

    private static int buildBlitShader() {
        String vert = """
                #version 330 core
                layout(location = 0) in vec2 aPos;
                out vec2 uv;
                void main() {
                    uv = aPos * 0.5 + 0.5;
                    gl_Position = vec4(aPos, 0.0, 1.0);
                }
                """;
        String frag = """
                #version 330 core
                in vec2 uv;
                out vec4 fragColor;
                uniform sampler2D uInput;
                void main() {
                    fragColor = texture(uInput, uv);
                }
                """;

        int vs = glCreateShader(GL_VERTEX_SHADER);
        glShaderSource(vs, vert);
        glCompileShader(vs);

        int fs = glCreateShader(GL_FRAGMENT_SHADER);
        glShaderSource(fs, frag);
        glCompileShader(fs);

        int program = glCreateProgram();
        glAttachShader(program, vs);
        glAttachShader(program, fs);
        glLinkProgram(program);
        glDeleteShader(vs);
        glDeleteShader(fs);

        glUseProgram(program);
        glUniform1i(glGetUniformLocation(program, "uInput"), 0);
        glUseProgram(0);
        return program;
    }
}
