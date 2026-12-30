package Ross.Modules.shaders;

import Ross.Modules.math.Vec3f;
import Ross.Modules.world.terrain.far.FarPiece;

/** Works out where the sun gets to on the map of the far land. */
public final class FarShadeShader extends Shader {

    /** Texels along a side of its groups. */
    public static final int GROUP = 8;

    public FarShadeShader() {
        super("/shaders/farland/shade.glsl", new ShaderDefines().put("GROUP", GROUP).put("SPACING", (float) FarPiece.SPACING));
    }

    @Override
    protected void bindAttributes() {
        // There are none.
    }

    /** The shader must be started. */
    public void loadSun(Vec3f sunDir) { uniform3f("sunDir", sunDir.x(), sunDir.y(), sunDir.z()); }
}
