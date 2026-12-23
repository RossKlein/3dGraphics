package Ross.Modules.world.terrain.noise;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * How fine the ground can be when its points are a given distance apart. Anything finer has to go before the points
 * are picked: a point would land on it or beside it by chance, and edges would come out as saw teeth.
 *
 * <p>Whatever fades out must fade to its average, or cliffs and mountains would shrink with distance.
 */
public final class Detail {

    /** Metres between points. */
    public final double spacing;

    public Detail(double spacing) {
        this.spacing = spacing;
    }

    /** 0 to 1: how much of a feature this many metres across still shows. All of it from 4 points on, none below 2. */
    public double shown(double size) {
        if (size >= 4 * spacing) return 1;
        return size <= 2 * spacing ? 0 : smoothstep(2, 4, size / spacing);
    }

    /** As {@link #shown}, for a value of such a feature: towards its average. Itself, to the bit, when all shows. */
    public double fade(double value, double average, double size) {
        double shown = shown(size);
        // The sum could round differently from the value
        return shown < 1 ? average + (value - average) * shown : value;
    }

    /**
     * How far to round off the fold of noise {@code size} metres across, in units of its fold. Averaged over the
     * spacing, a sharp crest is a small curve, and points that hit the kink by chance would make teeth of it.
     * None at 1 m or finer.
     */
    public double crestRounding(double size) {
        // 3 was measured: more lowers the mountains by metres, less leaves teeth
        return spacing <= 1 ? 0 : 3 * spacing / size;
    }

    /**
     * Metres either side of a hard border over which it blends. None at 1 m or finer, where the ground is meant to
     * have its hard borders.
     */
    public double borderBlend() {
        return spacing <= 1 ? 0 : spacing;
    }

    /** The width to give a steep step that is really {@code metres} wide: at least 2 points. */
    public double wide(double metres) {
        return Math.max(metres, 2 * spacing);
    }
}
