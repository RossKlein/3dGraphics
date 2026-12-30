package Ross.Instance.overlay;

import Ross.Modules.JobModule;
import Ross.Modules.scene.SceneManager;
import Ross.Modules.ui.RmlUi;

import org.lwjgl.glfw.GLFW;

/**
 * The document {@code res/ui/pause.rml}: resume, change the {@link SettingsMenu settings}, choose a world, or quit. The galleries have a
 * page of their own, {@code res/ui/galleries.rml}.
 * {@link ControlsHud} decides when it is shown.
 * Every method runs on the GL thread.
 */
final class PauseMenu {

    private static final String RESUME_ID    = "resume-btn";
    private static final String SETTINGS_ID  = "settings-btn";
    private static final String GALLERIES_ID = "galleries-btn";
    private static final String BACK_ID      = "galleries-back";
    private static final String QUIT_ID      = "quit-btn";
    private static final String WORLD_PREFIX = "world-";

    private enum Page { FIRST, SETTINGS, GALLERIES }

    private final JobModule    engine;
    private final SceneManager scenes;
    private final RmlUi        rmlUi;
    private final Runnable     resume;
    private final long         document;
    private final long         galleries;
    private final SettingsMenu settings;

    /** The page that is wanted, and the one that is up. */
    private Page wanted = Page.FIRST;
    private Page shown  = Page.FIRST;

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

        rmlUi.setEventCallback(this::happened);
        settings = new SettingsMenu(engine, rmlUi, () -> wanted = Page.FIRST);
        document = rmlUi.loadDocumentFromMemory(
                UiTemplate.fill("res/ui/pause.rml", "<!-- world-buttons -->", worldButtons(false))
                          .replace("<!-- in-a-gallery -->", inAGallery()));
        listen(document, false, RESUME_ID, SETTINGS_ID, GALLERIES_ID, QUIT_ID);
        galleries = rmlUi.loadDocumentFromMemory(
                UiTemplate.fill("res/ui/galleries.rml", "<!-- world-buttons -->", worldButtons(true)));
        listen(galleries, true, BACK_ID);
    }

    /** Hears the clicks on these buttons of a page and on those of its worlds, and hides it until it is wanted. */
    private void listen(long page, boolean ofGalleries, String... buttons) {
        if (page == 0) return;
        for (String button : buttons) rmlUi.addEventListener(page, button, "click");
        for (WorldKeys.Entry entry : WorldKeys.WORLDS) {
            if (entry.gallery() == ofGalleries) rmlUi.addEventListener(page, WORLD_PREFIX + entry.id(), "click");
        }
        rmlUi.hideDocument(page);
    }

    /** Whether the world that is shown is a gallery, as the page asks it. */
    private static String inAGallery() {
        StringBuilder any = new StringBuilder();
        for (WorldKeys.Entry entry : WorldKeys.WORLDS) {
            if (!entry.gallery()) continue;
            if (any.length() > 0) any.append(" || ");
            any.append("worldId == '").append(entry.id()).append("'");
        }
        return any.toString();
    }

    private static String worldButtons(boolean ofGalleries) {
        StringBuilder rml = new StringBuilder();
        for (WorldKeys.Entry entry : WorldKeys.WORLDS) {
            if (entry.gallery() != ofGalleries) continue;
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
        wanted = Page.FIRST;
        shown  = Page.FIRST;
        if (document != 0) rmlUi.showDocument(document);
        syncMouseButtons();
    }

    void hide() {
        settings.hide();
        if (galleries != 0) rmlUi.hideDocument(galleries);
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
        if (wanted != shown) turnPage();
    }

    private void turnPage() {
        switch (shown) {
            case FIRST     -> { if (document != 0) rmlUi.hideDocument(document); }
            case GALLERIES -> { if (galleries != 0) rmlUi.hideDocument(galleries); }
            case SETTINGS  -> settings.hide();
        }
        shown = wanted;
        switch (shown) {
            case FIRST     -> { if (document != 0) rmlUi.showDocument(document); }
            case GALLERIES -> { if (galleries != 0) rmlUi.showDocument(galleries); }
            case SETTINGS  -> settings.show();
        }
    }

    /** So that a button already held when the menu opens or closes does not count as a press or release. */
    private void syncMouseButtons() {
        for (int i = 0; i < prevMouseButtons.length; i++) {
            prevMouseButtons[i] = engine.inputHandler.isButtonDown(i);
        }
    }

    private void happened(String elementId, String eventType, String value) {
        if (eventType.equals("change")) settings.slid(elementId, value);
        else clicked(elementId);
    }

    private void clicked(String elementId) {
        if (RESUME_ID.equals(elementId)) {
            resume.run();
        } else if (SETTINGS_ID.equals(elementId)) {
            wanted = Page.SETTINGS;
        } else if (GALLERIES_ID.equals(elementId)) {
            wanted = Page.GALLERIES;
        } else if (BACK_ID.equals(elementId)) {
            wanted = Page.FIRST;
        } else if (QUIT_ID.equals(elementId)) {
            // The same as the window's close button: the render loop sees the flag after this frame.
            GLFW.glfwSetWindowShouldClose(engine.window.getWindowId(), true);
        } else if (elementId.startsWith(WORLD_PREFIX)) {
            WorldKeys.Entry entry = WorldKeys.entry(elementId.substring(WORLD_PREFIX.length()));
            if (entry == null) return;
            WorldKeys.load(entry, scenes);
            resume.run();
        } else {
            settings.clicked(elementId);
        }
    }
}
