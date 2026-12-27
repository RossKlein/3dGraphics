package Ross.Modules.accent;

import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;

/**
 * The bushes, moss, dead wood and the like that stand in one square.
 *
 * @param kind the place of its {@link Accent} in {@link Accents#ALL} times {@link Accent#VARIANTS}, and its variant
 * @param look {@link #LOOK} words per thing: its turn, then two signed normalised 16-bit numbers, how damp its ground is in
 *             the low one and how much lighter or darker it is than others in the high one
 */
public record AccentSquare(SquareKey key, short[] kind, float[] place, int[] look, float[] radius, float minY, float maxY) implements Square {

    public static final int LOOK = 3;

    @Override public int words() { return LOOK; }
}
