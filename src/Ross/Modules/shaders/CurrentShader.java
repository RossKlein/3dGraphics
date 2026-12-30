package Ross.Modules.shaders;

/** Paints the picture of running water once, for {@link WaterShader}: see {@code res/shaders/water/current.glsl}. */
public final class CurrentShader extends Shader {

    public CurrentShader() { super("/shaders/water/current.glsl", ShaderDefines.NONE); }

    @Override protected void bindAttributes() { }
}