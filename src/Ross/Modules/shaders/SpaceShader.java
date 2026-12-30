package Ross.Modules.shaders;

import Ross.Modules.space.Body;
import Ross.Modules.space.Globe;
import Ross.Modules.tree.V;

/** Draws space for the opening: the stars, or one body before them, see {@code res/shaders/space/}. */
public final class SpaceShader extends Shader {

    private SpaceShader(String fragment) { super("/shaders/sky/vertex.glsl", fragment); }

    /** Made up ones. */
    public static SpaceShader stars()   { return new SpaceShader("/shaders/space/stars.glsl"); }
    /** Those of the map on texture unit 0, turned as {@link #loadGlobe} has it. */
    public static SpaceShader starMap() { return new SpaceShader("/shaders/space/starmap.glsl"); }
    public static SpaceShader bodies()  { return new SpaceShader("/shaders/space/body.glsl"); }

    /**
     * The next body to draw. Only for {@link #bodies}, which must be started.
     *
     * @param towards unit vector from the camera to its middle
     * @param away    how far that is, in its radii
     * @param sun     from its middle to that of the sun, in its radii
     * @param body    whose colours and size it has
     * @param around  whether what is around it is drawn, and not the ball: a glow, dust, or air for the one with the map
     * @param mapped  whether it is painted with the map on texture unit 0, turned as {@link #loadGlobe} has it, and not with its colour
     */
    public void loadBody(V towards, double away, V sun, Body body, boolean around, boolean mapped) {
        uniform3f("uTowards", (float) towards.x(), (float) towards.y(), (float) towards.z());
        load("uSun", sun);
        uniform1f("uAway", (float) away);
        uniform1f("uRadius", (float) body.radius);
        uniform1i("uAround", around ? 1 : 0);
        uniform1i("uShines", body == Body.SUN ? 1 : 0);
        uniform1i("uMapped", mapped ? 1 : 0);
        setColour("uColour", body.colour);
    }

    /** How many times larger the stars are seen than they are. Not for {@link #bodies}. It must be started. */
    public void loadZoom(float zoom) { uniform1f("uZoom", zoom); }

    /** How the map is turned. Not for {@link #stars}. It must be started. */
    public void loadGlobe(Globe globe) {
        load("uPole", globe.pole());
        load("uMiddle", globe.middle());
        load("uEast", globe.east());
    }

    private void load(String name, V v) { uniform3f(name, (float) v.x(), (float) v.y(), (float) v.z()); }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}
