package Ross.Modules.nest;

import Ross.Modules.made.WorkingMemory;
import Ross.Modules.texture.ColourPacker;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Strokes;
import Ross.Modules.tree.TreeTexture;
import Ross.Modules.tree.TreeTextureRecipe;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** The pictures that a nest is covered with, each made once and kept. The layer of each is its ordinal, which {@code nest/fragment.glsl} knows. */
public enum NestTexture implements TreeTextureRecipe {

    /** Twigs that go round the nest, to the right in the picture, for what is seen between the real ones. */
    WOUND(1, 1900, .30f, .13f, 0x54443A),
    /** Twigs that lie in all directions, for the floor. */
    TANGLED(1, 1900, 3.2f, 0, 0x54443A),
    /** The bark of a real twig, which grows to the right. Grey, as each twig has a colour of its own. */
    BARK(.25f, 0, 0, 0, 0x909090);

    public static final int   TEXELS    = 1024;
    public static final float MAX_SLOPE = 2f;

    private static final float RELIEF = 1.7f;
    private static final int   SEED = 31;
    /** That one takes while it is painted. */
    private static final int   MEGABYTES = 150;

    private static final int   DARK = 0x17110D;
    private static final int[] TWIGS = {0x54443A, 0x44362E, 0x65533F, 0x78634C, 0x3A2E28, 0x8A745A};

    /** Metres that it covers. */
    public final float metres;
    private final int   twigs, mean;
    private final float spread, astray;

    /**
     * @param twigs  how many are laid
     * @param spread radians that they are off their way at most
     * @param astray the share of them that goes any way
     * @param mean   colour of the whole
     */
    NestTexture(float metres, int twigs, float spread, float astray, int mean) {
        this.metres = metres;
        this.twigs  = twigs;
        this.spread = spread;
        this.astray = astray;
        this.mean   = mean;
    }

    @Override public String folder() { return "nest"; }

    @Override public String id() { return name().toLowerCase(Locale.ROOT); }

    /** To be raised whenever what is painted changes. */
    @Override public int version() { return 1; }

    @Override public Object settings() { return List.of(name(), SEED, TEXELS, metres, MAX_SLOPE, RELIEF, twigs, spread, astray, mean); }

    @Override
    public TreeTexture make(BooleanSupplier cancelled) {
        return WorkingMemory.with(MEGABYTES, () -> {
            if (cancelled.getAsBoolean()) return null;
            // twice as fine as it is kept, which smooths the edges
            Painting painting = new Painting(2 * TEXELS, metres, SEED + ordinal());
            if (this == BARK) bark(painting); else lay(painting);
            if (cancelled.getAsBoolean()) return null;
            return TreeTextureRecipe.of(ColourPacker.pack(painting, mean, RELIEF, MAX_SLOPE, new float[3]));
        });
    }

    private void lay(Painting p) {
        p.everywhere((i, u, v) -> p.paint(i, DARK, 1));
        p.scatter(twigs, (x, y) -> {
            float heading = p.chance(astray) ? p.angle() : p.range(-spread, spread);
            if (p.chance(.5)) heading += (float) Math.PI;
            float deep = p.range(.002f, .030f), width = p.range(.006f, .014f);
            // those further down get less light
            int   colour = Painting.mix(DARK, p.vary(p.pick(TWIGS), .18f, .03f), .35f + .65f * deep / .030f);
            Strokes.blade(p, x, y, heading, p.range(.22f, .55f), width, p.range(-.35f, .35f), deep, deep + p.range(-.006f, .006f),
                    p.range(0, .006f), -.4f * width, .3f, colour, p.vary(colour, .15f, .02f));
        });
    }

    /** Fine furrows along the twig, and scars across it. */
    private static void bark(Painting p) {
        int furrows = p.next(), patches = p.next(), scars = p.next();
        p.everywhere((i, u, v) -> {
            float furrow = Noise.fbm(u, v, 5, 60, 3, .6f, furrows), patch = Noise.fbm(u, v, 9, 7, 3, .5f, patches);
            float scar   = Noise.smooth(.45f, .7f, Noise.gradient(u, v, 34, 5, scars));
            p.height[i] = .0011f * furrow + .0008f * scar;
            float light = 144 * (1 + .55f * furrow + .35f * patch - .3f * scar);
            p.paint(i, Painting.rgb(light * 1.03f, light, light * .95f), 1);
        });
    }
}
