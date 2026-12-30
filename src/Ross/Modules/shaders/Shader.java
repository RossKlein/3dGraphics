package Ross.Modules.shaders;

import Ross.Modules.math.Mat4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL41;
import org.lwjgl.opengl.GL43;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public abstract class Shader {

    private int programId;
    private final int[] stages;
    // Cached uniform locations — avoids a glGetUniformLocation call every frame.
    private final Map<String, Integer> uniformCache = new HashMap<>();

    public Shader(String vertexShaderFile, String fragmentShaderFile) {
        this(vertexShaderFile, fragmentShaderFile, ShaderDefines.NONE);
    }

    /** {@code defines} are visible to both stages. */
    protected Shader(String vertexShaderFile, String fragmentShaderFile, ShaderDefines defines) {
        stages = new int[] {loadShader(vertexShaderFile, GL20.GL_VERTEX_SHADER, defines),
                            loadShader(fragmentShaderFile, GL20.GL_FRAGMENT_SHADER, defines)};
        link(vertexShaderFile + " and " + fragmentShaderFile);
    }

    /** A compute shader, which has no other stage. */
    protected Shader(String computeShaderFile, ShaderDefines defines) {
        stages = new int[] {loadShader(computeShaderFile, GL43.GL_COMPUTE_SHADER, defines)};
        link(computeShaderFile);
    }

    private void link(String files) {
        programId = GL20.glCreateProgram();
        for (int stage : stages) GL20.glAttachShader(programId, stage);
        bindAttributes();
        GL20.glLinkProgram(programId);
        if (GL20.glGetProgrami(programId, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("Failed to link shaders " + files + "\n" + GL20.glGetProgramInfoLog(programId));
        }
    }

    protected abstract void bindAttributes();

    protected void bindAttributeLocation(int attributeNr, String variableName) {
        GL20.glBindAttribLocation(programId, attributeNr, variableName);
    }

    // ---- Uniform helpers ---------------------------------------------------

    private int uniformLocation(String name) {
        return uniformCache.computeIfAbsent(name,
                n -> GL20.glGetUniformLocation(programId, n));
    }

    protected void bindUniformMatrix4fvLocation(Mat4f matrix, String name, boolean transpose) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer fb = stack.mallocFloat(16);
            matrix.get(fb);
            GL20.glUniformMatrix4fv(uniformLocation(name), transpose, fb);
        }
    }

    protected void uniform1f(String name, float v) {
        GL20.glUniform1f(uniformLocation(name), v);
    }

    protected void uniform2f(String name, float x, float y) {
        GL20.glUniform2f(uniformLocation(name), x, y);
    }

    protected void uniform3f(String name, float x, float y, float z) {
        GL20.glUniform3f(uniformLocation(name), x, y, z);
    }

    protected void uniform2i(String name, int x, int y) {
        GL20.glUniform2i(uniformLocation(name), x, y);
    }

    protected void uniform1i(String name, int v) {
        GL20.glUniform1i(uniformLocation(name), v);
    }

    /** Sets a {@code vec3} for good from a colour written as {@code 0xRRGGBB}. The shader need not be started. */
    protected void setColour(String name, int rgb) {
        GL41.glProgramUniform3f(programId, uniformLocation(name),
                (rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f);
    }

    // ---- Program lifecycle -------------------------------------------------

    public void startShader() {
        GL20.glUseProgram(programId);
    }

    public void stopShader() {
        GL20.glUseProgram(0);
    }

    private static int loadShader(String file, int type, ShaderDefines defines) {
        List<String> files = new ArrayList<>();
        String source = ShaderSource.load(file, defines, files);
        int shaderId = GL20.glCreateShader(type);
        GL20.glShaderSource(shaderId, source);
        GL20.glCompileShader(shaderId);
        if (GL20.glGetShaderi(shaderId, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            StringBuilder message = new StringBuilder("Failed to compile shader " + file + "\n");
            // The log identifies files only by their source-string number.
            for (int i = 0; i < files.size(); i++) {
                message.append("source ").append(i).append(": ").append(files.get(i)).append('\n');
            }
            message.append(GL20.glGetShaderInfoLog(shaderId));
            throw new IllegalStateException(message.toString());
        }
        return shaderId;
    }

    public void exit() {
        stopShader();
        for (int stage : stages) {
            GL20.glDetachShader(programId, stage);
            GL20.glDeleteShader(stage);
        }
        GL20.glDeleteProgram(programId);
    }
}