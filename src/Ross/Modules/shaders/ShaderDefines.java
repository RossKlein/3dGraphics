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

    /** Defines a {@code vec3[N]} array; components past the third are ignored. */
    public ShaderDefines putColors(String name, float[][] rgb) {
        StringBuilder text = new StringBuilder("vec3[").append(rgb.length).append("](");
        for (int i = 0; i < rgb.length; i++) {
            if (i > 0) text.append(", ");
            text.append("vec3(").append(literal(rgb[i][0]))
                .append(", ").append(literal(rgb[i][1]))
                .append(", ").append(literal(rgb[i][2]))
                .append(')');
        }
        values.put(name, text.append(')').toString());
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
