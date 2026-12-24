package Ross.Modules.texture;

/** The fine surface of stone: grains of sand, crystals, and the speckle of their colour. */
public final class Grain {

    private Grain() { }

    /**
     * Rounded grains of about {@code size} metres and under them the white grain of single texels, which leaves no
     * pattern of the lattice to be seen.
     *
     * @param slope typical steepness of their sides
     * @param patch how much of the surface they leave smooth, 0 to 1
     */
    public static void rough(Canvas canvas, float size, float slope, float patch) {
        Fractal grains = canvas.fractal(size * 2.2f, .75);
        int     seed = canvas.next(), where = canvas.next();
        int     few = canvas.cells(.25f), texels = canvas.texels;
        float   high = slope * size * .75f, fine = slope * canvas.metres / texels * .35f;
        canvas.add((u, v) -> {
            float amount = 1 - patch * Noise.smooth(-.1f, .4f, Noise.fbm(u, v, few, few, 3, .6f, where));
            float white = Noise.unit((int) (u * texels), (int) (v * texels), seed) - .5f;
            return amount * (high * grains.fbm(u, v) + fine * white);
        });
    }

    /** Separate grains that stand proud, each a small dome. */
    public static void beads(Canvas canvas, float size, float high, float share) {
        Cells cells = new Cells(canvas.cells(size), canvas.cells(size), canvas.next());
        float cell  = canvas.metres / canvas.cells(size);
        canvas.add((u, v) -> {
            cells.at(u, v);
            if ((cells.id >>> 7 & 255) > share * 255) return 0;
            float r = .25f + (cells.id >>> 15 & 255) / 255f * .3f;
            float d = cells.f1 / r;
            return d < 1 ? high * r * cell / size * (1 - d * d) : 0;
        });
    }

    /** Light and dark grains of the mineral. */
    public static void speckle(Canvas canvas, float size, float strength) {
        Cells cells = new Cells(canvas.cells(size), canvas.cells(size), canvas.next());
        canvas.tint((u, v) -> {
            cells.at(u, v);
            float own = ((cells.id >>> 5 & 255) / 255f - .5f) * 2;
            return strength * own * own * own * (1 - Noise.smooth(.35f, .7f, cells.f1));
        });
    }

    /** Broad stains and clouds in the material. */
    public static void stain(Canvas canvas, float size, float strength) {
        Fractal noise = canvas.fractal(size, .62);
        canvas.tint((u, v) -> strength * 2 * noise.fbm(u, v));
    }
}
