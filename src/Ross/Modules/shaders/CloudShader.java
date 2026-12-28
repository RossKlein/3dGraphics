package Ross.Modules.shaders;

import Ross.Modules.math.Mat4f;
import org.lwjgl.opengl.GL20;

/** One step of drawing the clouds, see {@code res/shaders/clouds/}. Camera, sun and weather come from the {@code FrameData} uniform block. */
public final class CloudShader extends Shader {

    /** Texels along a side of the blocks that {@link #lightest} takes together. */
    public static final int BLOCK = 8;

    /** Frames that it takes to draw the picture of {@link #mirrored} once. */
    public static final int MIRROR_PARTS = 8;

    // Fixed by layout qualifiers in the GLSL.
    private static final int FIRST = 0, ZOOM_BEFORE = 1, MOVED = 2, ANY_BEFORE = 3;
    private static final int PART = 1, ORIGIN = 2, MIRROR_MOVED = 3, SHARE = 4;

    private CloudShader(String file, ShaderDefines defines) { super("/shaders/clouds/" + file, defines); }

    private CloudShader() { super("/shaders/smoothing/vertex.glsl", "/shaders/clouds/show.glsl"); }

    /** The noise that whole clouds are made of. */
    public static CloudShader shape() {
        return new CloudShader("noise.glsl", new ShaderDefines().put("EVEN_FROM", 0.042f).put("EVEN_TO", 0.617f));
    }

    /** The noise that eats into their sides. */
    public static CloudShader detail() { return new CloudShader("noise.glsl", new ShaderDefines().put("DETAIL", 1)); }

    /** Some rows of the map of how much sun gets through. */
    public static CloudShader shade() { return new CloudShader("shade.glsl", ShaderDefines.NONE); }

    /** That map made smaller, by the most that gets through anywhere in a block. */
    public static CloudShader lightest() { return new CloudShader("lightest.glsl", new ShaderDefines().put("BLOCK", BLOCK)); }

    /** What is seen of the clouds in this frame, roughly. */
    public static CloudShader march() { return new CloudShader("march.glsl", ShaderDefines.NONE); }

    /** A part of the small picture of the whole sky that water mirrors, see {@code common/cloudmirror.glsl}. */
    public static CloudShader mirrored() {
        return new CloudShader("march.glsl", new ShaderDefines().put("MIRRORED", 1).put("PARTS", MIRROR_PARTS));
    }

    /** The same blended with the frames before. */
    public static CloudShader blend() { return new CloudShader("blend.glsl", ShaderDefines.NONE); }

    /** Lays it over the world. */
    public static CloudShader show() { return new CloudShader(); }

    /** For {@link #shade} the first row, for {@link #march} the number of the frame, for {@link #mirrored} that of the picture. The shader has to be started, as for the others. */
    public void setFirst(int first) { GL20.glUniform1i(FIRST, first); }

    /** For {@link #mirrored}: which of the {@link #MIRROR_PARTS} is drawn. */
    public void setPart(int part) { GL20.glUniform1i(PART, part); }

    /**
     * For {@link #mirrored}.
     *
     * @param x      metres in the air of the place that it is seen from, as is {@code z}
     * @param movedX metres from the place that the last picture was seen from to there, as is {@code movedZ}
     * @param share  of the new picture, 0 to 1; the rest is of the last
     */
    public void setMirror(float x, float z, float movedX, float movedZ, float share) {
        GL20.glUniform2f(ORIGIN, x, z);
        GL20.glUniform2f(MIRROR_MOVED, movedX, movedZ);
        GL20.glUniform1f(SHARE, share);
    }

    /** For {@link #blend}: there is nothing to blend with. */
    public void setNoneBefore() { GL20.glUniform1i(ANY_BEFORE, 0); }

    /**
     * For {@link #blend}: the camera of the frame before.
     *
     * @param x metres that the camera has moved since against the air, as are {@code y} and {@code z}
     */
    public void setBefore(Mat4f view, Mat4f projection, float x, float y, float z) {
        GL20.glUniform1i(ANY_BEFORE, 1);
        bindUniformMatrix4fvLocation(view, "viewBefore", false);
        GL20.glUniform2f(ZOOM_BEFORE, projection.m00(), projection.m11());
        GL20.glUniform3f(MOVED, x, y, z);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}
