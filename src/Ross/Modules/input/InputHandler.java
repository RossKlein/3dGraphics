package Ross.Modules.input;

import org.lwjgl.glfw.*;

import java.util.Arrays;

/**
 * Keyboard and mouse state fed by GLFW callbacks, but for the cursor, which {@link #readMouse} asks for. While the cursor is
 * disabled, all of the mouse comes from {@link RawMouse}.
 *
 * <p>The callbacks run on the render thread, {@link RawMouse} has a thread to itself and the state is read on the update
 * thread, so every access to it holds this object's monitor. GLFW is never called while holding it, to keep the lock time
 * short.
 */
public class InputHandler {
    private final boolean[] keyboardKeys;
    private final boolean[] mouseButtons;
    private long windowId;
    private double xcursor, ycursor;
    // Filled by GLFW. Used by the render thread only
    private final double[] readX = new double[1], readY = new double[1];
    // All that the mouse has moved, and as much of it as the update thread has taken
    private double mouseX, mouseY;
    private MouseTravel taken = MouseTravel.NONE;
    private double scroll;
    private boolean focus;
    // Used while the cursor is disabled. Movement read off the cursor is less exact: GLFW puts it back in the middle of the
    // window every frame, and what the hand does in that moment is lost
    private RawMouse rawMouse;
    private boolean cursorDisabled;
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
        MouseTravel now = mouse();
        InputState state = new InputState(keyboardKeys.clone(), taken, now, (float) scroll);
        taken = now;
        scroll = 0;
        return state;
    }

    /** The mouse as of the newest event. Reading it takes nothing away from {@link #take}. */
    public synchronized MouseTravel mouse() {
        return new MouseTravel(mouseX, mouseY);
    }

    public void setCursorPos(double x, double y){
        GLFW.glfwSetCursorPos(forgetCursor(), x, y);
    }
    /** GLFW_CURSOR_DISABLED, GLFW_CURSOR_NORMAL, or GLFW_CURSOR_HIDDEN */
    public void setCursorMode(int glfwCursorMode) {
        long window = forgetCursor();
        if (window != 0) {
            synchronized (this) {
                cursorDisabled = glfwCursorMode == GLFW.GLFW_CURSOR_DISABLED;
            }
            if (glfwCursorMode != GLFW.GLFW_CURSOR_DISABLED) giveMouseBack();
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, glfwCursorMode);
        }
    }

    public void registerInputHandler(long windowId) {
        synchronized (this) {
            this.windowId = windowId;
            cursorKnown = false;
            cursorDisabled = true;
        }

        GLFW.glfwSetInputMode(windowId, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        // Not GLFW_RAW_MOUSE_MOTION: it reads the same reports, but on this thread, and frames wait for it
        rawMouse = RawMouse.start(new RawMouse.Listener() {
            @Override public void moved(double right, double down)      { moveMouse(right, down); }
            @Override public void pressed(int button, boolean down)     { pressButton(button, down); }
            @Override public void scrolled(double notches)              { turnWheel(notches); }
        });
        GLFW.glfwSetWindowFocusCallback(windowId, (window, focused) -> {
            synchronized (this) {
                focus = focused;
            }
            // Or Windows would not let the mouse work the window's frame, by which it may be brought back
            if (!focused) giveMouseBack();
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
        GLFW.glfwSetScrollCallback(windowId, (window, xoffset, yoffset) -> {
            synchronized (this) {
                scroll += yoffset;
            }
        });


    }

    /**
     * Takes over where the cursor is after the window's events, once a frame. The menus need it, and so does turning where
     * the mouse's own movement cannot be had. Render thread only.
     */
    public void readMouse() {
        if (!isFocus()) {
            // The cursor belongs to another program now, and is not where it was when it comes back
            forgetCursor();
            return;
        }
        if (takesMouse()) rawMouse.listen(true);
        if (rawMouse.isListening()) {
            // GLFW hears nothing of the cursor
            forgetCursor();
            return;
        }
        GLFW.glfwGetCursorPos(windowId, readX, readY);
        moveCursor(readX[0], readY[0]);
    }

    /**
     * Whether nobody needs the cursor. A button that is held was pressed by a message that GLFW got, and so has to be let go by one.
     * Asked after the window's events, so never while the window is dragged by its frame.
     */
    private boolean takesMouse() {
        synchronized (this) {
            if (!cursorDisabled) return false;
            if (!rawMouse.isListening()) for (boolean held : mouseButtons) if (held) return false;
        }
        return GLFW.glfwGetWindowAttrib(windowId, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
    }

    /** For the cursor. What is held now counts as let go, as nobody would hear of it. */
    private void giveMouseBack() {
        rawMouse.listen(false);
        synchronized (this) {
            Arrays.fill(mouseButtons, false);
        }
    }

    // On the mouse's own thread, which may still have some reports when it is asked to stop

    private synchronized void moveMouse(double right, double down) {
        if (!cursorDisabled || !focus) return;
        mouseX += right;
        mouseY += down;
    }

    private synchronized void pressButton(int button, boolean down) {
        if (cursorDisabled && focus) mouseButtons[button] = down;
    }

    private synchronized void turnWheel(double notches) {
        if (cursorDisabled && focus) scroll += notches;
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
