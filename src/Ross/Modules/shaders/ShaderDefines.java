package Ross.Modules.shaders;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ordered set of {@code #define}s injected into a shader as it is loaded, so
 * that a constant shared with Java has its value written down only once.
 */
public final class ShaderDefines {

    /** No defines.  Immutable: every {@code put} on it throws. */
    public static final ShaderDefines NONE = new ShaderDefines(Collections.emptyMap());

    private final Map<String, String> values;

    public ShaderDefines() {
        this(new LinkedHashMap<>());
    }

    private ShaderDefines(Map<String, String> values) {
        this.values = values;
    }

    public ShaderDefines put(String name, int value) {
        values.put(name, Integer.toString(value));
        return this;
    }

    public ShaderDefines put(String name, float value) {
        values.put(name, literal(value));
        return this;
    }

    /** Defines a {@code vec3} from a colour written as {@code 0xRRGGBB}. */
    public ShaderDefines putColor(String name, int rgb) {
        values.put(name, "vec3(" + literal((rgb >> 16 & 0xFF) / 255f)
                + ", " + literal((rgb >> 8 & 0xFF) / 255f)
                + ", " + literal((rgb & 0xFF) / 255f) + ")");
        return this;
    }

    /** Defines an array of {@code vec4}, one to a row of four numbers. */
    public ShaderDefines putRows(String name, double[][] rows) {
        StringBuilder all = new StringBuilder("vec4[](");
        for (int i = 0; i < rows.length; i++) {
            all.append(i == 0 ? "vec4(" : ", vec4(");
            for (int j = 0; j < 4; j++) all.append(j == 0 ? "" : ", ").append(literal((float) rows[i][j]));
            all.append(')');
        }
        values.put(name, all.append(')').toString());
        return this;
    }

    /** One {@code #define NAME value} line per entry, in insertion order. */
    String toGlsl() {
        StringBuilder glsl = new StringBuilder();
        values.forEach((name, value) ->
                glsl.append("#define ").append(name).append(' ').append(value).append('\n'));
        return glsl.toString();
    }

    private static String literal(float value) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("GLSL has no literal for " + value);
        }
        // Unlike String.format, never uses a locale's decimal comma.
        return Float.toString(value);
    }
}
