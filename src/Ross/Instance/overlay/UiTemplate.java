package Ross.Instance.overlay;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** An RML file with a part that is written by code, such as one row per world. */
final class UiTemplate {

    private UiTemplate() { }

    /**
     * The file with {@code placeholder} replaced, wherever it stands. The result is loaded from memory, where RmlUi cannot resolve paths
     * relative to the file, so links in it have to start with {@code /} (the working directory).
     */
    static String fill(String path, String placeholder, String content) {
        try {
            return Files.readString(Path.of(path)).replace(placeholder, content);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + path, e);
        }
    }
}
