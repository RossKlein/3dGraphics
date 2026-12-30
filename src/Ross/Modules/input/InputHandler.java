package Ross.Modules.input;

import org.lwjgl.glfw.*;

/**
 * Keyboard and mouse state fed by GLFW callbacks.
 *
 * <p>The callbacks run on the render thread and the state is read on the update thread, so every access to it holds this
 * object's monitor. GLFW is never called while holding it, to keep the lock time short.
 */
public class InputHandler {
    private final boolean[] keyboardKeys;
    private final boolean[] mouseButtons;
    private long windowId;
    private double xcursor, ycursor;
    private double mouseX, mouseY, scroll;
    private boolean focus;
    // False while the stored cursor position cannot be compared with the next one
    private boolean cursorKnown;


    public InputHandler() {
        keyboardKeys = new boolean[386];
        mouseButtons = new boolean[8];
        xcursor = 0;
        ycursor = 0;
        focus = true;
    }



    public synchronized boolean isKeyDown(int key){
        return keyboardKeys[key];
    }
    public synchronized boolean isButtonDown(int button) {
        return mouseButtons[button];
    }
    public synchronized double getXcursor() {
        return xcursor;
    }

    public synchronized double getYcursor() {
        return ycursor;
    }
    public synchronized boolean isFocus() { return focus;}

    /** The keys held now and the mouse and wheel movement since the previous call. */
    public synchronized InputState take() {
        InputState state = new InputState(keyboardKeys.clone(), (float) mouseX, (float) mouseY, (float) scroll);
        mouseX = 0;
        mouseY = 0;
        scroll = 0;
        return state;
    }

    public void setCursorPos(double x, double y){
        GLFW.glfwSetCursorPos(forgetCursor(), x, y);
    }
    /** GLFW_CURSOR_DISABLED, GLFW_CURSOR_NORMAL, or GLFW_CURSOR_HIDDEN */
    public void setCursorMode(int glfwCursorMode) {
        long window = forgetCursor();
        if (window != 0) {
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, glfwCursorMode);
        }
    }

    public void registerInputHandler(long windowId) {
        synchronized (this) {
            this.windowId = windowId;
            cursorKnown = false;
        }

        GLFW.glfwSetInputMode(windowId, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        GLFW.glfwSetWindowFocusCallback(windowId, (window, focused) -> {
            synchronized (this) {
                focus = focused;
            }
        });
        GLFW.glfwSetKeyCallback(windowId, (window, key, scancode, action, mods) -> {
            // GLFW reports keys it does not know as -1
            if(key < 0) {
                return;
            }
            if(key>=keyboardKeys.length){
                System.err.println("unidentified keyboard key pressed: " + key);
                return;
            }
            synchronized (this) {
                keyboardKeys[key] = action != GLFW.GLFW_RELEASE;
            }
        });
        GLFW.glfwSetMouseButtonCallback(windowId, (window, button, action, mods) -> {
            if(button < 0) {
                return;
            }
            if(button >= mouseButtons.length) {
                System.err.println("unidentified mouse button pressed: " + button);
                return;
            }
            synchronized (this) {
                mouseButtons[button] = action != GLFW.GLFW_RELEASE;
            }
        });
        GLFW.glfwSetCursorPosCallback(windowId, (window, xpos, ypos) -> moveCursor(xpos, ypos));
        GLFW.glfwSetScrollCallback(windowId, (window, xoffset, yoffset) -> {
            synchronized (this) {
                scroll += yoffset;
            }
        });


    }

    private synchronized void moveCursor(double x, double y) {
        if (cursorKnown) {
            mouseX += x - xcursor;
            mouseY += y - ycursor;
        }
        xcursor = x;
        ycursor = y;
        cursorKnown = true;
    }

    /**
     * Called before the cursor is made to jump, so the jump does not count as movement of the hand. Before, not after,
     * because the GLFW call may report the new position before it returns.
     *
     * @return the window to make the call on
     */
    private synchronized long forgetCursor() {
        cursorKnown = false;
        return windowId;
    }
}
