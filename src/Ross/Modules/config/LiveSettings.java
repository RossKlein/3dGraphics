package Ross.Modules.config;

import java.nio.file.Path;

/**
 * The {@link UserSettings} that apply now. Whoever asks {@link #now()} each time, instead of keeping a value, follows
 * a change in the settings menu at once. Any thread may ask; only the GL thread changes them.
 */
public final class LiveSettings {

    /** Where changes are saved, or null to forget them at the end. */
    private final Path file;

    private volatile UserSettings now;

    private LiveSettings(Path file, UserSettings now) {
        this.file = file;
        this.now  = now;
    }

    /** The settings saved in {@code file}, or the defaults if there is none. Changes are saved there. */
    public static LiveSettings open(Path file) {
        return new LiveSettings(file, SettingsFile.read(file));
    }

    /** Settings that are not saved. */
    public static LiveSettings of(UserSettings settings) {
        return new LiveSettings(null, settings);
    }

    public UserSettings now() { return now; }

    /**
     * Does not tell the window; the menu goes through {@link Ross.Modules.JobModule#changeSettings}.
     */
    public void change(UserSettings wanted) {
        if (wanted.equals(now)) return;
        now = wanted;
        if (file != null) SettingsFile.write(file, wanted);
    }
}