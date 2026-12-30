package Ross.Modules.view;

import Ross.Modules.config.LiveSettings;
import Ross.Modules.input.InputState;

/** The field of view: the wheel changes it, until another one is chosen in the settings menu. Update thread. */
final class Zoom {

    private static final float FOV_PER_SCROLL_STEP = 0.5f;
    private static final float MIN_FOV = 20f;
    private static final float MAX_FOV = 110f;

    private final LiveSettings settings;

    /** What the menu said when it was last asked. */
    private float followed;

    Zoom(LiveSettings settings) {
        this.settings = settings;
        this.followed = settings.now().fov();
    }

    /** @param fov so far, in degrees, as is what is returned */
    float changed(float fov, InputState input) {
        float chosen = settings.now().fov();
        if (chosen != followed) fov = followed = chosen;
        return Math.max(MIN_FOV, Math.min(MAX_FOV, fov - FOV_PER_SCROLL_STEP * input.scroll()));
    }
}