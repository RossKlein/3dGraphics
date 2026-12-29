package Ross.Modules.shaders;

/** One step of drawing shafts of light, see {@code res/shaders/shafts/}. The ground must be bound for the first. */
public final class ShaftShader extends Shader {

    /** Texels along a side of the groups of {@link #gather} and {@link #even}. */
    public static final int GROUP = 8;

    private ShaftShader(String file, ShaderDefines defines) { super("/shaders/shafts/" + file + ".glsl", defines); }

    private ShaftShader() { super("/shaders/smoothing/vertex.glsl", "/shaders/shafts/lay.glsl"); }

    /** Gathers the light on the way to a quarter of the pixels. */
    public static ShaftShader gather() { return new ShaftShader("gather", MistShader.defines().put("GROUP", GROUP)); }

    /** Takes the grain out of that. */
    public static ShaftShader even() { return new ShaftShader("even", new ShaderDefines().put("GROUP", GROUP)); }

    /** Lays that over the picture. */
    public static ShaftShader lay() { return new ShaftShader(); }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}