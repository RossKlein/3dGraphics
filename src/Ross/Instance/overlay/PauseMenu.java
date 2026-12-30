package Ross.Instance.overlay;

import Ross.Modules.JobModule;
import Ross.Modules.scene.SceneManager;
import Ross.Modules.ui.RmlUi;

import org.lwjgl.glfw.GLFW;

/**
 * The document {@code res/ui/pause.rml}: resume, change the {@link SettingsMenu settings}, choose a world, or quit.
 * {@link ControlsHud} decides when it is shown.
 * Every method runs on the GL thread.
 */
final class PauseMenu {

    private static final String RESUME_ID    = "resume-btn";
    private static final String SETTINGS_ID  = "settings-btn";
    private static final String QUIT_ID      = "quit-btn";
    private static final String WORLD_PREFIX = "world-";

    private final JobModule    engine;
    private final SceneManager scenes;
    private final RmlUi        rmlUi;
    private final Runnable     resume;
    private final long         document;
    private final SettingsMenu settings;

    /** Whether the settings are wanted instead of the first page, and whether they are up. */
    private boolean inSettings;
    private boolean settingsShown;

    private final boolean[] prevMouseButtons = new boolean[8];

    /**
     * Sets the event callback of {@code rmlUi}. The {@code hud} data model must exist already.
     *
     * @param resume leaves the pause
     */
    PauseMenu(JobModule engine, SceneManager scenes, RmlUi rmlUi, Runnable resume) {
        this.engine = engine;
        this.scenes = scenes;
        this.rmlUi  = rmlUi;
        this.resume = resume;

        rmlUi.setEventCallback((elementId, eventType, value) -> clicked(elementId));
        settings = new SettingsMenu(engine, rmlUi, () -> inSettings = false);
        document = rmlUi.loadDocumentFromMemory(
                UiTemplate.fill("res/ui/pause.rml", "<!-- world-buttons -->", worldButtons()));
        if (document == 0) return;

        rmlUi.addEventListener(document, RESUME_ID, "click");
        rmlUi.addEventListener(document, SETTINGS_ID, "click");
        rmlUi.addEventListener(document, QUIT_ID, "click");
        for (WorldKeys.Entry entry : WorldKeys.WORLDS) {
            rmlUi.addEventListener(document, WORLD_PREFIX + entry.id(), "click");
        }
        rmlUi.hideDocument(document);
    }

    private static String worldButtons() {
        StringBuilder rml = new StringBuilder();
        for (WorldKeys.Entry entry : WorldKeys.WORLDS) {
            String id      = entry.id();
            String current = "worldId == '" + id + "'";
            rml.append("<div id=\"").append(WORLD_PREFIX).append(id)
               .append("\" class=\"button world\" data-class-current=\"").append(current).append("\">")
               .append("<span class=\"key\">").append(entry.keyName()).append("</span>")
               .append("<span class=\"name\">").append(entry.title()).append("</span>")
               .append("<span class=\"mark\" data-if=\"").append(current).append("\">current</span>")
               .append("</div>\n");
        }
        return rml.toString();
    }

    /** Always opens on the first page. */
    void show() {
        inSettings    = false;
        settingsShown = false;
        if (document != 0) rmlUi.showDocument(document);
        syncMouseButtons();
    }

    void hide() {
        settings.hide();
        if (document != 0) rmlUi.hideDocument(document);
        syncMouseButtons();
    }

    /** Passes the cursor and mouse buttons to RmlUi; call once a frame while shown. */
    void forwardMouse(int width, int height) {
        int mx = (int) engine.inputHandler.getXcursor();
        int my = (int) engine.inputHandler.getYcursor();
        mx = Math.max(0, Math.min(mx, width - 1));
        my = Math.max(0, Math.min(my, height - 1));
        rmlUi.mouseMove(mx, my, 0);

        for (int b = 0; b < 3; b++) {
            boolean down = engine.inputHandler.isButtonDown(b);
            if (down != prevMouseButtons[b]) {
                if (down) rmlUi.mouseDown(b, 0);
                else      rmlUi.mouseUp(b, 0);
                prevMouseButtons[b] = down;
            }
        }
        // Not in the click itself, which RmlUi is still working through.
        if (inSettings != settingsShown) turnPage();
    }

    private void turnPage() {
        settingsShown = inSettings;
        if (inSettings) {
            if (document != 0) rmlUi.hideDocument(document);
            settings.show();
        } else {
            settings.hide();
            if (document != 0) rmlUi.showDocument(document);
        }
    }

    /** So that a button already held when the menu opens or closes does not count as a press or release. */
    private void syncMouseButtons() {
        for (int i = 0; i < prevMouseButtons.length; i++) {
            prevMouseButtons[i] = engine.inputHandler.isButtonDown(i);
        }
    }

    private void clicked(String elementId) {
        if (RESUME_ID.equals(elementId)) {
            resume.run();
        } else if (SETTINGS_ID.equals(elementId)) {
            inSettings = true;
        } else if (QUIT_ID.equals(elementId)) {
            // The same as the window's close button: the render loop sees the flag after this frame.
            GLFW.glfwSetWindowShouldClose(engine.window.getWindowId(), true);
        } else if (elementId.startsWith(WORLD_PREFIX)) {
            WorldKeys.Entry entry = WorldKeys.entry(elementId.substring(WORLD_PREFIX.length()));
            if (entry == null) return;
            scenes.request(entry.world().get());
            resume.run();
        } else {
            settings.clicked(elementId);
        }
    }
}
