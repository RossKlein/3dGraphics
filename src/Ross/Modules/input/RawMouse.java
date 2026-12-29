package Ross.Modules.input;

import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Platform;
import org.lwjgl.system.Pointer;
import org.lwjgl.system.windows.MSG;
import org.lwjgl.system.windows.User32;

/**
 * Reads what the mouse itself reports, on a thread of its own. Windows only.
 *
 * <p>GLFW can read the same, but report by report and on the render thread before it draws. With a mouse of 4000 reports a
 * second that took 10 ms of a frame, and 130 at worst, because new ones kept coming in. Here many are fetched at a time,
 * and no frame waits for them.
 *
 * <p>While this listens, Windows sends the program no other messages of the mouse. GLFW takes those until none is left,
 * whether anybody asked for them or not, and that alone held up frames for up to 80 ms. So clicks and the wheel come from
 * here too, and whoever needs the cursor has to let this stop listening.
 */
final class RawMouse {

    /** Told on the mouse's thread. */
    interface Listener {
        /** In the mouse's own steps, to the right and down. */
        void moved(double right, double down);

        /** @param button as GLFW counts them */
        void pressed(int button, boolean down);

        /** @param notches away from the hand */
        void scrolled(double notches);
    }

    // From winuser.h. The sizes and places are those of 64 bit Windows.
    private static final long MESSAGE_ONLY = -3;                // HWND_MESSAGE
    private static final int  NO_OTHER_MESSAGES = 0x30, REMOVE = 0x1;         // RIDEV_NOLEGACY, RIDEV_REMOVE
    private static final int  WAKE = User32.QS_RAWINPUT | User32.QS_POSTMESSAGE, FOREVER = -1, FAILED = -1;
    private static final int  LISTEN_OR_NOT = User32.WM_APP;    // a message of our own, that something else is wanted now
    private static final int  DEVICE_BYTES = 16, HEADER_BYTES = 24;
    private static final int  SIZE = 4, FLAGS = 24, BUTTONS = 28, TURNED = 30, RIGHT = 36, DOWN = 40;    // in a report, whose type comes first
    private static final int  A_MOUSE = 0, ABSOLUTE = 1, WHOLE_DESKTOP = 2;
    private static final int  BUTTON_COUNT = 5, WHEEL = 0x400;  // two bits for each button, pressed and let go, and then the wheel
    private static final double NOTCH = 120;
    private static final int  ROOM = 64 * 1024;                 // bytes, for more than a thousand reports

    private final Listener listener;

    private volatile boolean wanted, listening;
    /** That the reports go to, never seen. 0 until there is one. */
    private volatile long window;

    /** The last place reported by a device that sends places and not steps, such as a remote desktop. */
    private double placeX = Double.NaN, placeY;

    private RawMouse(Listener listener) {
        this.listener = listener;
    }

    static RawMouse start(Listener listener) {
        RawMouse mouse = new RawMouse(listener);
        if (Platform.get() == Platform.WINDOWS && Pointer.BITS64) {
            Thread thread = new Thread(mouse::run, "mouse");
            thread.setDaemon(true);
            thread.start();
        }
        return mouse;
    }

    /** Whether it is listening now, which it never is where that cannot be had. */
    boolean isListening() { return listening; }

    /** Asks it to listen or to stop. It does so within a moment. */
    void listen(boolean wanted) {
        if (this.wanted == wanted) return;
        this.wanted = wanted;
        long window = this.window;
        if (window != 0) User32.PostMessage(null, window, LISTEN_OR_NOT, 0, 0);
    }

    private void run() {
        long reports = MemoryUtil.nmemAlignedAlloc(16, ROOM);
        try {
            // The reports go to a window's thread, so this thread needs one
            window = User32.CreateWindowEx(null, 0, "Message", null, 0, 0, 0, 0, 0, MESSAGE_ONLY, 0, 0, 0);
            if (window != 0) fetch(reports);
            System.err.println("[Input] Windows does not give the mouse's own movement; the cursor's is used");
        } finally {
            if (listening) register(false);
            listening = false;
            MemoryUtil.nmemAlignedFree(reports);
        }
    }

    /** For the whole program, but only while it is in front. */
    private boolean register(boolean listen) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            long device = stack.ncalloc(8, 1, DEVICE_BYTES);
            MemoryUtil.memPutShort(device, (short) 1);        // generic desktop controls,
            MemoryUtil.memPutShort(device + 2, (short) 2);    // of which mice
            MemoryUtil.memPutInt(device + 4, listen ? NO_OTHER_MESSAGES : REMOVE);
            MemoryUtil.memPutAddress(device + 8, listen ? window : 0);
            return JNI.callPI(device, 1, DEVICE_BYTES, function("RegisterRawInputDevices")) != 0;
        }
    }

    /** Returns only when Windows fails. */
    private void fetch(long reports) {
        long wait = function("MsgWaitForMultipleObjects"), seen = function("GetQueueStatus"), read = function("GetRawInputBuffer");
        try (MemoryStack stack = MemoryStack.stackPush()) {
            long bytes = stack.nmalloc(4, 4);
            MSG  asked = MSG.malloc(stack);
            while (true) {
                boolean listen = wanted;
                if (listen != listening) {
                    if (!register(listen)) return;
                    // The cursor may have gone anywhere meanwhile, which is no movement of the hand
                    placeX = Double.NaN;
                    listening = listen;
                }
                // For nothing (0, 0, 0) but messages. LWJGL has no call with the second as a pointer, which is the same for a 0.
                if (JNI.callPI(0L, 0, 0, FOREVER, WAKE, wait) == FAILED) return;
                while (User32.PeekMessage(asked, window, LISTEN_OR_NOT, LISTEN_OR_NOT, User32.PM_REMOVE)) { }
                JNI.callI(WAKE, seen);    // or the next wait would not wait
                int count;
                do {
                    MemoryUtil.memPutInt(bytes, ROOM);
                    count = JNI.callPPI(reports, bytes, HEADER_BYTES, read);
                    if (count == FAILED) return;
                    add(reports, count);
                } while (count > 0);
            }
        }
    }

    private void add(long report, int count) {
        double right = 0, down = 0;
        for (int i = 0; i < count; i++) {
            if (MemoryUtil.memGetInt(report) == A_MOUSE) {
                int buttons = MemoryUtil.memGetShort(report + BUTTONS);
                if (buttons != 0) press(buttons, MemoryUtil.memGetShort(report + TURNED));
                int flags = MemoryUtil.memGetShort(report + FLAGS);
                int x = MemoryUtil.memGetInt(report + RIGHT), y = MemoryUtil.memGetInt(report + DOWN);
                if ((flags & ABSOLUTE) == 0) {
                    right += x;
                    down  += y;
                } else {
                    // Places run from 0 to 65535 over the screen, or over all screens together.
                    boolean whole = (flags & WHOLE_DESKTOP) != 0;
                    double px = x / 65535.0 * User32.GetSystemMetrics(whole ? User32.SM_CXVIRTUALSCREEN : User32.SM_CXSCREEN);
                    double py = y / 65535.0 * User32.GetSystemMetrics(whole ? User32.SM_CYVIRTUALSCREEN : User32.SM_CYSCREEN);
                    if (!Double.isNaN(placeX)) {
                        right += px - placeX;
                        down  += py - placeY;
                    }
                    placeX = px;
                    placeY = py;
                }
            }
            // The next one starts at a multiple of 8 bytes.
            report += MemoryUtil.memGetInt(report + SIZE) + 7 & ~7;
        }
        if (right != 0 || down != 0) listener.moved(right, down);
    }

    private void press(int buttons, int turned) {
        for (int i = 0; i < BUTTON_COUNT; i++) {
            // Left and right can be the other way round in the settings of Windows, which the reports know nothing of
            int button = i < 2 && User32.GetSystemMetrics(User32.SM_SWAPBUTTON) != 0 ? 1 - i : i;
            if ((buttons & 1 << 2 * i) != 0)     listener.pressed(button, true);
            if ((buttons & 1 << 2 * i + 1) != 0) listener.pressed(button, false);
        }
        if ((buttons & WHEEL) != 0) listener.scrolled(turned / NOTCH);
    }

    private static long function(String name) {
        return User32.getLibrary().getFunctionAddress(name);
    }
}
