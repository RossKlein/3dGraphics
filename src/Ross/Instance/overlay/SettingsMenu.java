package Ross.Instance.overlay;

import Ross.Modules.JobModule;
import Ross.Modules.config.UserSettings;
import Ross.Modules.ui.RmlUi;

import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.Stream;

/**
 * The document {@code res/ui/settings.rml}, a page of the {@link PauseMenu}: one row for each setting, which takes
 * effect and is saved as soon as it is clicked or slid. Every method runs on the GL thread.
 */
final class SettingsMenu {

    private static final String MODEL = "settings";

    private static final String BACK_ID  = "settings-back";
    private static final String RESET_ID = "settings-reset";
    private static final String LESS     = "less-";
    private static final String MORE     = "more-";
    private static final String FLIP     = "flip-";
    private static final String SLIDE    = "slide-";
    /** Behind the name of a row's text in the data model: where its slider stands. */
    private static final String AT       = "At";

    private static final UserSettings DEFAULT = UserSettings.DEFAULT;

    /**
     * One row.
     *
     * @param id      of the row's elements, and the name of its text in the data model
     * @param flips   true if the row has one button that goes back and forth, false if it has - and + or a slider
     * @param slide   its slider, or null if it has buttons
     * @param shown   what the row says
     * @param stepped the settings after a click: 1 for + or the only button, -1 for -. Null for a slider
     * @param reset   the settings with this one as it is by default
     */
    private record Row(String id, String label, boolean flips, Slide slide, Function<UserSettings, String> shown,
                       BiFunction<UserSettings, Integer, UserSettings> stepped,
                       Function<UserSettings, UserSettings> reset) { }

    /** A slider: its two ends, how far one step goes, and the setting it moves. */
    private record Slide(double least, double most, double step, ToDoubleFunction<UserSettings> value,
                         BiFunction<UserSettings, Double, UserSettings> with) {

        /** Where it stands, which is one of its ends for a setting further out that was typed into the file. */
        double at(UserSettings s) { return Math.max(least, Math.min(most, value.applyAsDouble(s))); }
    }

    private static final List<Row> ROWS = List.of(
            // Times the default, because degrees per pixel say nothing to anyone. The sliders go by whole percent of it.
            slider("sensitivity", "Mouse sensitivity", 5, 300, 5,
                    s -> 100.0 * s.mouseSensitivity() / DEFAULT.mouseSensitivity(),
                    (s, percent) -> s.withMouseSensitivity((float) (DEFAULT.mouseSensitivity() * percent / 100)),
                    SettingsMenu::times),
            // Times the one above.
            slider("flight", "Flight sensitivity", 5, 300, 5,
                    s -> 100.0 * s.flightSensitivity(),
                    (s, percent) -> s.withFlightSensitivity((float) (percent / 100)),
                    SettingsMenu::times),
            number("speed", "Flying speed",
                    new double[] {5, 10, 15, 20, 25, 30, 40, 50, 60, 70, 80, 100, 120, 150, 200, 250, 300, 400, 500, 600, 800, 1000},
                    UserSettings::flySpeed,
                    (s, speed) -> s.withFlySpeed(speed.floatValue()),
                    speed -> String.format(Locale.ROOT, "%.0f m/s", speed)),
            number("fov", "Field of view",
                    new double[] {40, 45, 50, 55, 60, 65, 70, 75, 80, 85, 90, 95, 100, 105, 110},
                    UserSettings::fov,
                    (s, degrees) -> s.withFov(degrees.floatValue()),
                    degrees -> String.format(Locale.ROOT, "%.0f\u00b0", degrees)),
            // Of the world only: this menu and everything else on top of it stay sharp.
            number("resolution", "Resolution",
                    new double[] {50, 55, 60, 65, 70, 75, 80, 85, 90, 95, 100},
                    s -> 100.0 * s.pictureScale(),
                    (s, percent) -> s.withPictureScale((float) (percent / 100)),
                    percent -> String.format(Locale.ROOT, "%.0f%%", percent)),
            onOff("tonemapping", "Tonemapping (AgX)", UserSettings::toneMapped, UserSettings::withToneMapped),
            onOff("correction", "Colour correction", UserSettings::colourCorrected, UserSettings::withColourCorrected),
            onOff("occlusion", "Ambient occlusion (GTAO)", UserSettings::ambientOcclusion, UserSettings::withAmbientOcclusion),
            onOff("shafts", "Light shafts", UserSettings::lightShafts, UserSettings::withLightShafts),
            onOff("gloss", "Shiny leaves", UserSettings::glossyLeaves, UserSettings::withGlossyLeaves),
            onOff("bloom", "Bloom", UserSettings::bloom, UserSettings::withBloom),
            onOff("maximized", "Open maximized", UserSettings::maximized, UserSettings::withMaximized),
            onOff("vsync", "V-sync", UserSettings::vsync, UserSettings::withVsync),
            // No limit is the most there can be, though it is written as 0.
            number("limit", "Frame limit",
                    new double[] {30, 60, 75, 100, 120, 144, 165, 240, Double.POSITIVE_INFINITY},
                    s -> s.maxFps() == 0 ? Double.POSITIVE_INFINITY : s.maxFps(),
                    (s, limit) -> s.withMaxFps(limit.isInfinite() ? 0 : limit),
                    limit -> limit.isInfinite() ? "none" : String.format(Locale.ROOT, "%.0f fps", limit)));

    private final JobModule engine;
    private final RmlUi     rmlUi;
    private final Runnable  back;
    private final long      document;

    /** @param back leaves the page */
    SettingsMenu(JobModule engine, RmlUi rmlUi, Runnable back) {
        this.engine = engine;
        this.rmlUi  = rmlUi;
        this.back   = back;

        rmlUi.createDataModel(MODEL, new String[0],
                ROWS.stream().flatMap(row -> Stream.of(row.id(), row.id() + AT)).toArray(String[]::new));
        // Before there are sliders, which would tell that they were moved to nothing.
        write();
        document = rmlUi.loadDocumentFromMemory(UiTemplate.fill("res/ui/settings.rml", "<!-- settings -->", rows()));
        if (document == 0) return;

        rmlUi.addEventListener(document, BACK_ID, "click");
        rmlUi.addEventListener(document, RESET_ID, "click");
        for (Row row : ROWS) {
            if (row.slide() != null) {
                rmlUi.addEventListener(document, SLIDE + row.id(), "change");
            } else if (row.flips()) {
                rmlUi.addEventListener(document, FLIP + row.id(), "click");
            } else {
                rmlUi.addEventListener(document, LESS + row.id(), "click");
                rmlUi.addEventListener(document, MORE + row.id(), "click");
            }
        }
        rmlUi.hideDocument(document);
    }

    private static String rows() {
        StringBuilder rml = new StringBuilder();
        for (Row row : ROWS) {
            rml.append("<div class=\"setting\"><span class=\"label\">").append(row.label()).append("</span>");
            if (row.slide() != null) {
                Slide slide = row.slide();
                rml.append("<span class=\"percent\">{{").append(row.id()).append("}}</span>")
                   .append("<input type=\"range\" id=\"").append(SLIDE).append(row.id())
                   .append("\" min=\"").append(slide.least()).append("\" max=\"").append(slide.most())
                   .append("\" step=\"").append(slide.step())
                   .append("\" data-attr-value=\"").append(row.id()).append(AT).append("\"/>");
            } else if (row.flips()) {
                rml.append(button(FLIP, row, "flip", "{{" + row.id() + "}}"));
            } else {
                rml.append(button(LESS, row, "step", "-"))
                   .append("<span class=\"value\">{{").append(row.id()).append("}}</span>")
                   .append(button(MORE, row, "step", "+"));
            }
            rml.append("</div>\n");
        }
        return rml.toString();
    }

    private static String button(String does, Row row, String look, String text) {
        return "<div id=\"" + does + row.id() + "\" class=\"" + look + "\">" + text + "</div>";
    }

    void show() {
        if (document == 0) return;
        write();
        rmlUi.showDocument(document);
    }

    void hide() {
        if (document != 0) rmlUi.hideDocument(document);
    }

    /** Anything clicked in the pause menu's documents; what is not of this page is left alone. */
    void clicked(String elementId) {
        if (BACK_ID.equals(elementId)) {
            back.run();
            return;
        }
        UserSettings settings = engine.settings.now();
        for (Row row : ROWS) {
            if (RESET_ID.equals(elementId)) {
                settings = row.reset().apply(settings);
            } else if (elementId.equals(MORE + row.id()) || elementId.equals(FLIP + row.id())) {
                settings = row.stepped().apply(settings, 1);
            } else if (elementId.equals(LESS + row.id())) {
                settings = row.stepped().apply(settings, -1);
            }
        }
        change(settings);
    }

    /** A slider that was moved, by the mouse or by {@link #write()}. */
    void slid(String elementId, String to) {
        for (Row row : ROWS) {
            if (!elementId.equals(SLIDE + row.id())) continue;
            Slide  slide = row.slide();
            double value = Double.parseDouble(to);
            // It only stands on whole steps. One put to the step nearest to the setting has not changed it.
            if (Math.abs(value - slide.at(engine.settings.now())) < 0.501 * slide.step()) return;
            change(slide.with().apply(engine.settings.now(), value));
        }
    }

    private void change(UserSettings wanted) {
        if (wanted.equals(engine.settings.now())) return;
        engine.changeSettings(wanted);
        write();
    }

    private void write() {
        UserSettings now = engine.settings.now();
        for (Row row : ROWS) {
            rmlUi.setModelString(MODEL, row.id(), row.shown().apply(now));
            if (row.slide() != null) rmlUi.setModelString(MODEL, row.id() + AT, Double.toString(row.slide().at(now)));
        }
    }

    // ---- Kinds of row ------------------------------------------------------

    /** 1.00 for 100 percent. */
    private static String times(double percent) { return String.format(Locale.ROOT, "%.2f", percent / 100); }

    /** @param step how far apart the values are that it can stand on */
    private static Row slider(String id, String label, double least, double most, double step, ToDoubleFunction<UserSettings> value,
                              BiFunction<UserSettings, Double, UserSettings> with, Function<Double, String> text) {
        return new Row(id, label, false, new Slide(least, most, step, value, with),
                s -> text.apply(value.applyAsDouble(s)),
                null,
                s -> with.apply(s, value.applyAsDouble(DEFAULT)));
    }

    /** @param steps the values that - and + go through, from least to most */
    private static Row number(String id, String label, double[] steps, ToDoubleFunction<UserSettings> value,
                              BiFunction<UserSettings, Double, UserSettings> with, Function<Double, String> text) {
        return new Row(id, label, false, null,
                s -> text.apply(value.applyAsDouble(s)),
                (s, way) -> with.apply(s, next(steps, value.applyAsDouble(s), way)),
                s -> with.apply(s, value.applyAsDouble(DEFAULT)));
    }

    private static Row onOff(String id, String label, Function<UserSettings, Boolean> value,
                             BiFunction<UserSettings, Boolean, UserSettings> with) {
        return new Row(id, label, true, null,
                s -> value.apply(s) ? "On" : "Off",
                (s, way) -> with.apply(s, !value.apply(s)),
                s -> with.apply(s, value.apply(DEFAULT)));
    }

    /** The nearest step above or below a value, which may lie between two if it was typed into the file. */
    private static double next(double[] steps, double value, int way) {
        // Rounding makes a step that was stored as a float come back slightly off.
        double off = 0.001;
        if (way > 0) {
            for (double step : steps) if (step > value + off) return step;
        } else {
            for (int i = steps.length - 1; i >= 0; i--) if (steps[i] < value - off) return steps[i];
        }
        return value;
    }
}