package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Breaks the line of cliff rims against the sky. On a rim slabs lie on top and lean out, broken blocks stand up, and
 * behind them outcrops show here and there.
 */
public final class RimRule implements RockRule {

    /** Prominence per metre of a rock's width: where rim rocks start, and where there are the most. */
    private static final double LEAST = 0.09, MOST = 0.25;
    /** How much of the ground must be coast cliff. */
    private static final double ROCKY = 0.15;
    /** Degrees of slope beyond which it is face and not rim. */
    private static final double FACE = 50;
    /** Share of the spots that get a rock: huge, large, medium. */
    private static final double HUGE_COVER = 0.25, LARGE_COVER = 0.2, MEDIUM_COVER = 0.05;
    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] WEIGHTS = {0.3, 3, 1.5, 3, 0.7, 0};
    private static final double SMALLEST = 0.6, LARGEST = 1.2;
    private static final double HIDDEN_LEAST = 0.3, HIDDEN_MOST = 0.45;

    /** Metres behind the brink over which outcrops thin out, and of the patches that they come in. */
    private static final double SET_BACK = 30, PATCH = 24;
    /** Degrees of slope up to which ground counts as lying behind a rim. */
    private static final double BEHIND = 34;
    /** Share of the spots right behind the brink, in a patch, that get one: large and medium. */
    private static final double LARGE_BEHIND = 0.22, MEDIUM_BEHIND = 0.06;
    private static final double[] SET_BACK_WEIGHTS = {0, 3, 0, 2, 0, 0};
    /** Metres from the brink within which a rock on gentle ground still breaks its line. */
    private static final double AT_BRINK = 18;
    /** Share of an outcrop behind a rim that is below the ground. */
    private static final double BURIED_LEAST = 0.66, BURIED_MOST = 0.8;

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        if (spot.slope > FACE || spot.height < 3 || spot.mountain > SteepRule.MOUNTAIN) return;
        if (spot.coastCliff > ROCKY) rim(spot, out);
        if (spot.slope < BEHIND) setBack(spot, out);
    }

    private static double prominence(Spot spot) {
        double width = Math.min(Spot.FOOT_REACH, spot.size.metres);
        return smoothstep(LEAST, MOST, spot.prominence / Math.max(6, width));
    }

    private void rim(Spot spot, List<PlacedRock> out) {
        double rim = prominence(spot);
        // left bare in stretches, or the rim would only grow a second, even line
        double stretch = smoothstep(0.3, 0.65,
                Hash.noise(spot.seed, 21 + spot.size.ordinal(), spot.x, spot.z, 4 * spot.size.metres));
        double share = switch (spot.size) {
            case HUGE   -> HUGE_COVER;
            case LARGE  -> LARGE_COVER;
            case MEDIUM -> MEDIUM_COVER;
            default     -> 0;
        };
        if (spot.random(11) >= share * rim * stretch) return;
        // a swell of the grass far from any drop is no rim
        boolean gentle = spot.slope < BEHIND;
        if (gentle && spot.brinkDistance() > AT_BRINK) return;

        RockKind kind = Laying.pick(spot, gentle ? SET_BACK_WEIGHTS : WEIGHTS, 12);
        double scale = SMALLEST + (LARGEST - SMALLEST) * spot.random(13);
        double hidden = HIDDEN_LEAST + (HIDDEN_MOST - HIDDEN_LEAST) * spot.random(14);
        double lean = kind.form() == RockKind.Form.SLAB ? 0.2 * spot.random(15) : 0.05;
        double[] turn = Laying.bedded(spot, Math.PI / 2, 0.1, lean, 16);
        Laying.lay(spot, kind, turn, scale, hidden, out);
    }

    /** Outcrops unevenly far behind the brink, so that a rim seen from above is a band with gaps and not a line. */
    private void setBack(Spot spot, List<PlacedRock> out) {
        double most = spot.size == RockSize.LARGE ? LARGE_BEHIND : spot.size == RockSize.MEDIUM ? MEDIUM_BEHIND : 0;
        if (most == 0 || spot.coastCliff <= 0 || spot.random(71) >= most / 2) return;
        double distance = spot.brinkDistance();
        if (distance >= SET_BACK) return;
        double patch = smoothstep(0.45, 0.7, Hash.noise(spot.seed, 72, spot.x, spot.z, PATCH));
        if (spot.random(72) >= patch * (1 - distance / SET_BACK)) return;

        RockKind kind = Laying.pick(spot, SET_BACK_WEIGHTS, 73);
        double scale = SMALLEST + (LARGEST - SMALLEST) * spot.random(74);
        double[] turn = Laying.bedded(spot, Math.PI / 2, 0.3, 0, 75);
        Laying.layOvergrown(spot, kind, turn, scale,
                BURIED_LEAST + (BURIED_MOST - BURIED_LEAST) * spot.random(77), out);
    }
}
