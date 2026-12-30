package Ross.Modules.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * {@link UserSettings} as lines of {@code name=value}. Only what differs from {@link UserSettings#DEFAULT} is written,
 * so that a default changed in the code still reaches whoever never touched that setting.
 */
final class SettingsFile {

    private static final String HEADER = """
            # Saved by the settings menu. Only what differs from the defaults in UserSettings.java stands here,
            # under the names used there. Delete a line, or the file, to go back to the default.
            """;

    private SettingsFile() { }

    /** A value that is missing or makes no sense is the default. Never throws. */
    static UserSettings read(Path file) {
        if (!Files.exists(file)) return UserSettings.DEFAULT;
        Properties lines = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) {
            lines.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[Settings] Could not read " + file + ", using the defaults: " + e);
            return UserSettings.DEFAULT;
        }
        UserSettings d = UserSettings.DEFAULT;
        return new UserSettings(
                (int) number(lines, "windowWidth", d.windowWidth(), 320, 16384),
                (int) number(lines, "windowHeight", d.windowHeight(), 200, 16384),
                yes(lines, "maximized", d.maximized()),
                (float) number(lines, "fov", d.fov(), 20, 110),
                (float) number(lines, "mouseSensitivity", d.mouseSensitivity(), 0.0001, 10),
                (float) number(lines, "flightSensitivity", d.flightSensitivity(), 0.01, 10),
                (float) number(lines, "flySpeed", d.flySpeed(), 1, 1000),
                yes(lines, "vsync", d.vsync()),
                number(lines, "maxFps", d.maxFps(), 0, 1000),
                (float) number(lines, "pictureScale", d.pictureScale(), 0.5, 1),
                yes(lines, "toneMapped", d.toneMapped()),
                yes(lines, "colourCorrected", d.colourCorrected()),
                yes(lines, "ambientOcclusion", d.ambientOcclusion()),
                yes(lines, "lightShafts", d.lightShafts()),
                yes(lines, "glossyLeaves", d.glossyLeaves()),
                yes(lines, "bloom", d.bloom()),
                yes(lines, "wireframe", d.wireframe()),
                (int) number(lines, "shadowResolution", d.shadowResolution(), 256, 8192),
                (float) number(lines, "shadowDistance", d.shadowDistance(), 10, 20000));
    }

    /** Written aside and moved into place, so that a crash cannot leave half a file. Never throws. */
    static void write(Path file, UserSettings settings) {
        Map<String, Object> defaults = values(UserSettings.DEFAULT);
        StringBuilder text = new StringBuilder(HEADER);
        values(settings).forEach((name, value) -> {
            if (!value.equals(defaults.get(name))) text.append(name).append('=').append(value).append('\n');
        });
        Path part = file.resolveSibling(file.getFileName() + ".part");
        try {
            Files.writeString(part, text);
            Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.err.println("[Settings] Could not save " + file + ": " + e);
        }
    }

    private static Map<String, Object> values(UserSettings s) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("windowWidth", s.windowWidth());
        values.put("windowHeight", s.windowHeight());
        values.put("maximized", s.maximized());
        values.put("fov", s.fov());
        values.put("mouseSensitivity", s.mouseSensitivity());
        values.put("flightSensitivity", s.flightSensitivity());
        values.put("flySpeed", s.flySpeed());
        values.put("vsync", s.vsync());
        values.put("maxFps", s.maxFps());
        values.put("pictureScale", s.pictureScale());
        values.put("toneMapped", s.toneMapped());
        values.put("colourCorrected", s.colourCorrected());
        values.put("ambientOcclusion", s.ambientOcclusion());
        values.put("lightShafts", s.lightShafts());
        values.put("glossyLeaves", s.glossyLeaves());
        values.put("bloom", s.bloom());
        values.put("wireframe", s.wireframe());
        values.put("shadowResolution", s.shadowResolution());
        values.put("shadowDistance", s.shadowDistance());
        return values;
    }

    private static double number(Properties lines, String name, double usual, double least, double most) {
        String text = lines.getProperty(name);
        if (text == null) return usual;
        try {
            double value = Double.parseDouble(text.trim());
            if (value >= least && value <= most) return value;
        } catch (NumberFormatException e) {
            // Told below, like a number that is out of range.
        }
        return ignored(name, text, usual);
    }

    private static boolean yes(Properties lines, String name, boolean usual) {
        String text = lines.getProperty(name);
        if (text == null) return usual;
        return switch (text.trim()) {
            case "true"  -> true;
            case "false" -> false;
            default      -> ignored(name, text, usual);
        };
    }

    private static <T> T ignored(String name, String text, T usual) {
        System.err.println("[Settings] '" + text + "' does not do for " + name + ", using " + usual);
        return usual;
    }
}