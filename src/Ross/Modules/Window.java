package Ross.Modules;

import Ross.Modules.config.UserSettings;
import Ross.Modules.profile.Profiler;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWFramebufferSizeCallback;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLUtil;
import org.lwjgl.opengl.KHRDebug;
import org.lwjgl.system.Callback;

import java.util.Set;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.glViewport;


public class Window {

    /** The id of NVIDIA's "Pixel transfer is synchronized with 3D rendering". */
    private static final int NVIDIA_PIXEL_TRANSFER_SYNCHRONISED = 0x20052;

    private final JobModule jobModule;

    private long windowId;
    private String title;
    private int x, y;
    /** Written by the resize callback on the render thread, read by the update thread too. */
    private volatile int w, h;
    private int resizable;
    private long fullscreen;
    private int vSync;
    private final boolean opensMaximized;
    /** Asked for by {@link #setMaximized} and not done yet, or null. */
    private Boolean wantedMaximized;

    public Window(JobModule taskModule, UserSettings settings) {
        this.jobModule = taskModule;
        windowId = 0;
        title = "Window";
        x = -1;
        y = -1;
        w = settings.windowWidth();
        h = settings.windowHeight();
        resizable = GLFW_TRUE;
        fullscreen = 0;
        vSync = settings.vsync() ? GLFW_TRUE : GLFW.GLFW_FALSE;
        opensMaximized = settings.maximized();
        taskModule.setWindow(this);
    }

    public long getWindowId() {
        return windowId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
        if (windowId != 0) {
            GLFW.glfwSetWindowTitle(windowId, title);
        }
    }

    public int getX() {
        return x;
    }

    public void setX(int x) {
        this.x = x;
        if (windowId != 0) {
            GLFW.glfwSetWindowPos(windowId, x, y);
        }
    }

    public int getY() {
        return y;
    }

    public void setY(int y) {
        this.y = y;
        if (windowId != 0) {
            GLFW.glfwSetWindowPos(windowId, x, y);
        }
    }

    public void setPos(int x, int y) {
        this.x = x;
        this.y = y;
        if (windowId != 0) {
            GLFW.glfwSetWindowPos(windowId, x, y);
        }
    }

    public int getW() {
        return w;
    }

    public void setW(int w) {
        this.w = w;
        if (windowId != 0) {
            GLFW.glfwSetWindowSize(windowId, w, h);
        }
    }

    public int getH() {
        return h;
    }

    public void setH(int h) {
        this.h = h;
        if (windowId != 0) {
            GLFW.glfwSetWindowSize(windowId, w, h);
        }
    }

    public void setSize(int w, int h) {
        this.w = w;
        this.h = h;
        if (windowId != 0) {
            GLFW.glfwSetWindowSize(windowId, w, h);
        }
    }

    public boolean getFullscreen() {
        return fullscreen == GLFW_TRUE;
    }

    public void setFullscreen(boolean fullscreen) {
        if (fullscreen) {
            this.fullscreen = GLFW.glfwGetPrimaryMonitor();
        } else {
            this.fullscreen = GLFW.GLFW_FALSE;
        }
        if (windowId != 0) {
            create(0);
        }
    }

    public boolean getvSync() {
        return vSync == GLFW_TRUE;
    }

    public void setvSync(boolean vSync) {
        if (vSync) {
            this.vSync = GLFW_TRUE;
        } else {
            this.vSync = GLFW.GLFW_FALSE;
        }
        if (windowId != 0) {
            GLFW.glfwSwapInterval(this.vSync);
            tellProfiler();
        }
    }

    private void tellProfiler() {
        GLFWVidMode screen = GLFW.glfwGetVideoMode(GLFW.glfwGetPrimaryMonitor());
        Profiler.setScreen(getvSync() && screen != null ? 1000.0 / screen.refreshRate() : 0);
    }

    /**
     * Maximizes the window, or gives it back the size it had. Done between frames, because the frame's pictures are
     * made anew in the new size. GL thread only.
     */
    public void setMaximized(boolean maximized) {
        wantedMaximized = maximized;
    }


    public void setVisible(boolean visible) {
        if (windowId == 0) {
            return;
        }
        if (visible) {
            GLFW.glfwShowWindow(windowId);
        } else {
            GLFW.glfwHideWindow(windowId);
        }
    }

    public boolean isClosed() {
        if (windowId == 0) {
            return true;
        }
        return GLFW.glfwWindowShouldClose(windowId);
    }

    public void create(long sharedWindow) {
        boolean initSuccess = GLFW.glfwInit();
        if (!initSuccess) {
            throw new IllegalStateException("Failed to initialize GLFW");
        }

        GLFW.glfwDefaultWindowHints();
        glfwWindowHint(GLFW_OPENGL_DEBUG_CONTEXT, GLFW_TRUE);
        glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        glfwWindowHint(GLFW.GLFW_RESIZABLE, resizable);
        glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 4);
        glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 6);
        glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);


        // The hint keeps w and h as the size to go back to.
        glfwWindowHint(GLFW.GLFW_MAXIMIZED, opensMaximized ? GLFW_TRUE : GLFW.GLFW_FALSE);

        if( x == -1&&y == -1) {
            GLFWVidMode vidMode = GLFW.glfwGetVideoMode( GLFW.glfwGetPrimaryMonitor());
            this.x = (vidMode.width() - w) / 2;
            this.y = (vidMode.height() - h) / 2;
        }



        glfwWindowHint(GLFW.GLFW_POSITION_X, x);
        glfwWindowHint(GLFW.GLFW_POSITION_Y, y);

        windowId = GLFW.glfwCreateWindow(w, h, title, fullscreen, sharedWindow);

        if(windowId == 0){
            throw new IllegalStateException( "failed to create display");
        }

        // Not the size asked for if the window is maximized.
        int[] width = new int[1], height = new int[1];
        GLFW.glfwGetFramebufferSize(windowId, width, height);
        if (width[0] > 0 && height[0] > 0) {
            w = width[0];
            h = height[0];
        }

        GLFW.glfwMakeContextCurrent(windowId);
        GLFW.glfwSwapInterval(vSync);
        tellProfiler();
        GL.createCapabilities();

        Callback debugProc = GLUtil.setupDebugMessageCallback();

        GL11.glClearColor(1f, 1f, 1f, 1f);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LESS);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glCullFace(GL11.GL_BACK);


        GLFWFramebufferSizeCallback resizeCallback = new GLFWFramebufferSizeCallback() {
            @Override
            public void invoke(long window, int width, int height) {
                if (width <= 0 || height <= 0) {
                    return;
                }
                glViewport(0, 0, width, height);
                Window.this.w = width;
                Window.this.h = height;
                jobModule.onFramebufferResized(width, height);
            }
        };

        glfwSetFramebufferSizeCallback(windowId, resizeCallback);
        GL11.glEnable(KHRDebug.GL_DEBUG_OUTPUT);
        GL11.glEnable(KHRDebug.GL_DEBUG_OUTPUT_SYNCHRONOUS);

// Disable NOTIFICATION-level messages
        KHRDebug.glDebugMessageControl(
                GL11.GL_DONT_CARE, // source
                GL11.GL_DONT_CARE, // type
                KHRDebug.GL_DEBUG_SEVERITY_NOTIFICATION, // severity
                (int[]) null,
                false // disabled
        );
        // NVIDIA says so of every small texture upload between draws, such as a terrain tile or a line of text
        KHRDebug.glDebugMessageControl(KHRDebug.GL_DEBUG_SOURCE_API, KHRDebug.GL_DEBUG_TYPE_PERFORMANCE, GL11.GL_DONT_CARE,
                new int[] {NVIDIA_PIXEL_TRANSFER_SYNCHRONISED}, false);

        System.out.println("GL_RENDERER: " + GL11.glGetString(GL11.GL_RENDERER));


    }

    /** What the window, the keyboard and the mouse did. Just before a frame is drawn, so that it shows the newest movement. */
    public void readEvents() {
        try (Profiler.Scope s = Profiler.scope("window events")) {
            if (wantedMaximized != null) {
                if (wantedMaximized) GLFW.glfwMaximizeWindow(windowId); else GLFW.glfwRestoreWindow(windowId);
                wantedMaximized = null;
            }
            GLFW.glfwPollEvents();
        }
    }

    /** Shows the frame that was drawn. */
    public void show() {
        // Where the drawing thread is held when the card is behind, or until the screen takes the picture with v-sync.
        try (Profiler.Scope s = Profiler.waiting("swap: card or screen")) {
            GLFW.glfwSwapBuffers(windowId);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        }

    }


    public void exit() {
        setVisible(false);
        GLFW.glfwDestroyWindow(windowId);
        GLFW.glfwTerminate();
    }



}
