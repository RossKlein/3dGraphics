package Ross.Modules.coral;

import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;

/**
 * The corals that stand in one square.
 *
 * @param kind {@link CoralKind#id}
 * @param look {@link #LOOK} words per coral: its turn, then red, green and blue of its body from the lowest byte up with its
 *             {@link CoralKind.Skin} above them, then those of its tips with a number of its own above them
 */
public record CoralSquare(SquareKey key, short[] kind, float[] place, int[] look, float[] radius, float minY, float maxY)
        implements Square {

    public static final int LOOK = 4;

    @Override public int words() { return LOOK; }
}
