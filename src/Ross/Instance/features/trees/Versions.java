package Ross.Instance.features.trees;

import Ross.Modules.math.Vec3f;
import Ross.Modules.texture.Noise;
import Ross.Modules.tree.Detail;
import Ross.Modules.view.Tick;
import org.lwjgl.glfw.GLFW;

/** Which version of a tree is drawn from how far. One dissolves into the next, both drawn and the pixels divided between them. */
public final class Versions {

    /** Metres over which each version but the first takes over from the one before. */
    private static final float[] FROM = {0, 76, 150, 230, 330}, TO = {0, 112, 190, 290, 420};
    /** Metres above its foot that a tree is measured to. */
    private static final float HEIGHT = 40;

    /** Metres to the sides of a layer of the shadow map up to which trees cast into it with a finer version. Twigs would never show. */
    private static final float CASTING_MIDDLE = 100, CASTING_DISTANT = 450;

    /** What all trees are drawn in, or null for each by its distance. */
    private static volatile Detail forced;

    private Versions() { }

    /** The pixels that a version of a tree has: from and to which threshold of the dither. */
    record Share(float from, float to) {
        static final Share ALL = new Share(0, 1);

        boolean none() { return from >= to; }

        boolean all() { return from <= 0 && to >= 1; }
    }

    /** Which pixels a version of a tree has. Those of all versions together are every pixel once. */
    static Share share(Detail detail, double x, double z, Vec3f camera) {
        float away = away((float) (x - camera.x()), -camera.y(), (float) (z - camera.z()));
        int   i    = detail.ordinal();
        return new Share(taken(i + 1, away), taken(i, away));
    }

    /** Metres to a tree whose foot is there from the camera. */
    static float away(float x, float y, float z) {
        y += HEIGHT;
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    /** How far a version, by its number, has taken over at a distance from those before it: 0 to 1. */
    static float taken(int version, float away) {
        if (version == 0) return 1;
        if (version == FROM.length) return 0;
        Detail only = forced;
        return only == null ? Noise.smooth(FROM[version], TO[version], away) : only.ordinal() >= version ? 1 : 0;
    }

    /** What a tree casts shadows with, however it is drawn itself, by the metres to the sides of the shadow map's layer. */
    static Detail casting(float radius) {
        return radius <= CASTING_MIDDLE ? Detail.MIDDLE : radius <= CASTING_DISTANT ? Detail.DISTANT : Detail.FURTHEST;
    }

    /** For the player. */
    public static String title() {
        Detail only = forced;
        return only == null ? "By distance" : only.title;
    }

    /** L goes through the versions. One for each world that has them. */
    static final class Key {
        private boolean wasDown;

        void update(Tick tick) {
            boolean down = tick.input().isKeyDown(GLFW.GLFW_KEY_L);
            if (down && !wasDown) {
                int next = forced == null ? 0 : forced.ordinal() + 1;
                forced = next == Detail.values().length ? null : Detail.values()[next];
            }
            wasDown = down;
        }
    }
}
