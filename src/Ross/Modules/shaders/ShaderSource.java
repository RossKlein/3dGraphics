package Ross.Modules.shaders;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads GLSL from the classpath and preprocesses it: injects
 * {@link ShaderDefines} after the {@code #version} line and expands
 * {@code #include "common/x.glsl"}, with paths relative to {@code /shaders/}.
 *
 * Each file is included at most once per shader.  {@code #line} directives keep
 * compile errors pointing at the original file and line.
 */
final class ShaderSource {

    private static final String INCLUDE_ROOT = "/shaders/";

    private static final Pattern VERSION = Pattern.compile("\\s*#\\s*version\\b.*");
    private static final Pattern INCLUDE =
            Pattern.compile("\\s*#\\s*include\\s+\"([^\"]+)\"\\s*(//.*)?");

    private ShaderSource() {}

    static String load(String path, ShaderDefines defines) {
        return load(path, defines, new ArrayList<>());
    }

    /**
     * As {@link #load(String, ShaderDefines)}, also appending to {@code files}
     * every file read.  A file's position in the list is the source-string
     * number the compiler reports for it, so the list must be passed in empty.
     */
    static String load(String path, ShaderDefines defines, List<String> files) {
        List<String> lines = read(path, null);
        int version = 0;
        while (version < lines.size() && !VERSION.matcher(lines.get(version)).matches()) version++;
        if (version == lines.size()) {
            throw new IllegalStateException("No #version line in shader " + path);
        }

        files.add(path);
        StringBuilder out = new StringBuilder();
        // #version must stay ahead of everything else, defines included.
        for (int i = 0; i <= version; i++) out.append(lines.get(i)).append('\n');
        out.append(defines.toGlsl());
        appendLineDirective(out, version + 2, 0);
        expand(lines, version + 1, 0, files, out);
        return out.toString();
    }

    private static void expand(List<String> lines, int from, int file,
                               List<String> files, StringBuilder out) {
        for (int i = from; i < lines.size(); i++) {
            Matcher include = INCLUDE.matcher(lines.get(i));
            if (!include.matches()) {
                out.append(lines.get(i)).append('\n');
                continue;
            }
            String path = INCLUDE_ROOT + include.group(1);
            if (files.contains(path)) {
                out.append('\n');   // holds the place of the directive in the line count
                continue;
            }
            List<String> included = read(path, files.get(file));
            int index = files.size();
            files.add(path);
            appendLineDirective(out, 1, index);
            expand(included, 0, index, files, out);
            appendLineDirective(out, i + 2, file);
        }
    }

    /** Declares that the next line is line {@code line} of source string {@code file}. */
    private static void appendLineDirective(StringBuilder out, int line, int file) {
        out.append("#line ").append(line).append(' ').append(file).append('\n');
    }

    private static List<String> read(String path, String includedFrom) {
        String origin = includedFrom == null ? "" : ", included from " + includedFrom;
        try (InputStream in = ShaderSource.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Shader file not found: " + path + origin);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't read shader file " + path + origin, e);
        }
    }
}
