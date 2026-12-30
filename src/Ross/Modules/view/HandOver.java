package Ross.Modules.view;

import Ross.Modules.config.LiveSettings;
import Ross.Modules.input.InputState;
import org.lwjgl.glfw.GLFW;

/**
 * A camera that is the player's until a sequence takes it, see {@link #lead}, and that the player takes back with F, wherever it is then. At
 * the end of its sequence it waits for that, so that the sequence can still be wound back.
 */
public final class HandOver implements MovementController {

    private final Modes        player;
    private final LiveSettings settings;

    /** The player's, or a {@link Led}. Written by the update thread only. */
    private volatile MovementController now;

    private boolean fWasDown;

    public HandOver(Modes player, LiveSettings settings) {
        this.player   = player;
        this.settings = settings;
        this.now      = player;
    }

    @Override
    public boolean lead(Led led) {
        fWasDown = true;    // a press that has begun before is not meant for it
        now      = led;
        return true;
    }

    @Override
    public Camera move(Camera camera, InputState input, double seconds, Obstacles in) {
        if (now != player) {
            boolean f     = input.isKeyDown(GLFW.GLFW_KEY_F);
            boolean takes = f && !fWasDown;
            fWasDown = f;
            if (!takes) return now.move(camera, input, seconds, in);
            camera = player.begin(new Camera(camera.position(), camera.rotation(), settings.now().fov()));
            now    = player;
        }
        return player.move(camera, input, seconds, in);
    }

    @Override public Camera look(Camera camera, float mouseX, float mouseY) { return now.look(camera, mouseX, mouseY); }

    @Override public boolean glides() { return now.glides(); }

    @Override public Led led() { return now.led(); }

    @Override public float speed() { return now.speed(); }

    @Override public Kind kind() { return now.kind(); }
}
