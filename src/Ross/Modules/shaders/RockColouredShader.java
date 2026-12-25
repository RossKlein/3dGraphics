package Ross.Modules.shaders;

import Ross.Modules.rock.RockCharacter;

/**
 * A shader that draws rock, by way of {@code common/rock.glsl}. The colours of a world's stone are uniforms, set once
 * when it is made: were they written into the source, the driver would have to compile it anew for every world.
 */
abstract class RockColouredShader extends Shader {

    RockColouredShader(String vertexShaderFile, String fragmentShaderFile, ShaderDefines defines) {
        super(vertexShaderFile, fragmentShaderFile, defines);
    }

    /**
     * @param dry  the stone of arid places
     * @param damp that of humid ones
     */
    final void setColours(RockCharacter.Stone dry, RockCharacter.Stone damp) {
        setColour("dryLight",  dry.light());
        setColour("dryDark",   dry.dark());
        setColour("dampLight", damp.light());
        setColour("dampDark",  damp.dark());
    }
}
