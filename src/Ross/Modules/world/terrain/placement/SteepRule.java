package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Covers the steep ground of coasts and hills with rocks that become the face of it. Mountains are
 * {@link MountainRule}'s, but where one has a {@link Crag} the wall of a coast is added to what lies there.
 *
 * <ul>
 * <li>On a steep coastal bank the large ones stand upright, in the {@link Formation} of their stretch, and make a sheer wall of it.
 * <li>A gentler bank has outcrops where it is steeper or bulges: few, broad, low rocks that lie along the slope,
 *     mostly inside it, with soil over their backs.
 * </ul>
 */
public final class SteepRule implements RockRule {

    /** Degrees: the first rocks, and from where on every spot has one. */
    private static final double SPARSE = 37, COMPLETE = 47;
    /** Degrees up to which a bank that is not walled has outcrops, not faces. */
    private static final double OUTCROP = 47;
    /** Degrees over which gentle rock, in boulders and slabs, gives way to sheer walls and pillars. */
    private static final double GENTLE = 46, SHEER = 60;

    /** How much of each form is wanted: boulder, slab, tall, broken, cluster, face. */
    private static final double[] ON_GENTLE  = {1.2, 2, 0.5, 3, 1.5, 0.4};
    private static final double[] ON_SHEER   = {0.2, 0.8, 1.5, 2, 2.5, 4};
    private static final double[] IN_OUTCROP = {0, 3, 0, 1.5, 0, 2};

    /** Degrees from which a coastal bank is walled, and how much of a coastal cliff the ground must be for it. */
    private static final double WALL = 44, COASTAL = 0.2;
    /** Half heights that the top of a large rock of a coast may be above the hill behind it: more, and it stands there by itself. */
    private static final double ABOVE_HILL = 0.12;
    /** Metres from the coastline beyond which a hill is inland. */
    private static final double INLAND = 150;
    /** Share of the spots that get a rock on complete cover: huge and large. */
    private static final double HUGE_COVER = 0.6, LARGE_COVER = 0.5;
    /** Scales of the copies. */
    private static final double SMALLEST = 0.8, LARGEST = 1.5;
    /** Share of a rock below the ground, and of those that stand further out. */
    private static final double HIDDEN_LEAST = 0.38, HIDDEN_MOST = 0.56, PROUD = 0.24, PROUD_SHARE = 0.12;
    /** The same for an outcrop. */
    private static final double BURIED_LEAST = 0.66, BURIED_MOST = 0.8;
    /** Degrees from which the whole of a bank may crop out, and not only where it bulges. */
    private static final double CROPS = 43;
    /** Share of the outcrops that the cover of a face would give, and how much larger each is. */
    private static final double OUTCROPS = 0.5, BROADER = 1.2;
    /** Share of the way from upright to the ground's normal that an outcrop leans. */
    private static final double ALONG_SLOPE = 0.6;
    /** Radians that the front strays from downhill. */
    private static final double FACE_YAW = Math.toRadians(14), YAW = Math.toRadians(55),
            ALONG_YAW = Math.toRadians(12);

    /**
     * Metres that the rocks of a {@link Crag} stand out further than those of a coastal bank: so few that the plates close
     * the gaps between them.
     */
    private static final double BEFORE_PLATES = 1;
    /** Share of the large rocks of a coastal bank that it has: many small ones make it restless. */
    private static final double CRAG_LARGE = 0.3;
    /** Degrees of slope from which they do: on less, among grass, they would look strewn. */
    private static final double CRUMBLES = 43;

    /** How much of a mountain the ground must be for {@link MountainRule} to have it, and of these only crags. */
    static final double MOUNTAIN = 0.1;

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        if (spot.slope <= SPARSE || spot.height < -5) return;
        if (spot.mountain > MOUNTAIN) {
            if (Crag.at(spot)) crag(spot, smoothstep(SPARSE, COMPLETE, spot.slope), out);
            return;
        }
        int first = out.size();
        coast(spot, smoothstep(SPARSE, COMPLETE, spot.slope), out);
        for (int i = first; i < out.size(); i++) out.set(i, intoHill(spot, out.get(i)));
    }

    /** The rock, let down into the ground if it would stand up out of the hill. */
    private static PlacedRock intoHill(Spot spot, PlacedRock r) {
        double half = Laying.half(r.kind())[1] * r.scale();
        double above = r.y() + 2 * half - spot.heightUphill(Spot.FOOT_REACH) - ABOVE_HILL * half;
        return above <= 0 ? r : new PlacedRock(r.kind(), r.x(), r.y() - above, r.z(), r.turn(), r.scale(), r.soil());
    }

    /** The wall of a coastal bank, moved out as the plates of the mountain would hide it. */
    private static void crag(Spot spot, double steep, List<PlacedRock> out) {
        if (spot.size != RockSize.HUGE && spot.size != RockSize.LARGE || spot.slope < CRUMBLES) return;
        if (spot.size == RockSize.LARGE && spot.random(9) >= CRAG_LARGE) return;
        int first = out.size();
        Formation.at(spot).place(spot, steep, out);
        double level = Math.hypot(spot.nx, spot.nz), dx = spot.nx / level * BEFORE_PLATES, dz = spot.nz / level * BEFORE_PLATES;
        for (int i = first; i < out.size(); i++) {
            PlacedRock r = out.get(i);
            out.set(i, new PlacedRock(r.kind(), r.x() + dx, r.y(), r.z() + dz, r.turn(), r.scale(), r.soil()));
        }
    }

    private void coast(Spot spot, double steep, List<PlacedRock> out) {
        boolean large = spot.size == RockSize.HUGE || spot.size == RockSize.LARGE;
        boolean wall = large && spot.coastCliff > COASTAL && spot.slope > WALL;
        // inland, away from any cliff of the coast, a large rock on a gentle hill looks dropped there
        if (large && spot.coastCliff <= 0 && spot.shore > INLAND && spot.slope < OUTCROP) return;
        if (wall) {
            Formation.at(spot).place(spot, steep, out);
            return;
        }
        // the treads of a stepped cliff stay clear: its rocks are those of the walls between them
        if (large && spot.stepped > Formation.OF_ITS_OWN) return;
        double share = switch (spot.size) {
            case HUGE   -> HUGE_COVER;
            case LARGE  -> LARGE_COVER;
            default     -> 0;
        };
        double cover = share * steep * steep;
        if (spot.random(1) >= cover) return;

        double scale = SMALLEST + (LARGEST - SMALLEST) * spot.random(5);
        if (spot.slope < OUTCROP) {
            // on even ground a rock that the soil does not reach looks set down
            if (spot.slope < CROPS && spot.prominence <= 0 || spot.random(8) >= OUTCROPS) return;
            RockKind kind = Laying.pick(spot, IN_OUTCROP, 2);
            double[] turn = Laying.bedded(spot, ALONG_YAW, ALONG_SLOPE, 0, 7);
            Laying.layOvergrown(spot, kind, turn, BROADER * scale,
                    BURIED_LEAST + (BURIED_MOST - BURIED_LEAST) * spot.random(4), out);
        } else {
            double sheer = smoothstep(GENTLE, SHEER, spot.slope);
            RockKind kind = Laying.pick(spot, between(ON_GENTLE, ON_SHEER, sheer), 2);
            boolean proud = spot.random(3) < PROUD_SHARE && spot.size != RockSize.HUGE;
            double hidden = proud ? PROUD : HIDDEN_LEAST + (HIDDEN_MOST - HIDDEN_LEAST) * spot.random(4);
            double[] turn = Laying.bedded(spot, yaw(kind, YAW), 0.3 * spot.random(6), 0, 7);
            Laying.lay(spot, kind, turn, scale, hidden, out);
        }
    }

    private static double yaw(RockKind kind, double other) {
        return kind.form() == RockKind.Form.FACE ? FACE_YAW : other;
    }

    private static double[] between(double[] from, double[] to, double share) {
        double[] weights = new double[from.length];
        for (int i = 0; i < weights.length; i++) weights[i] = from[i] + (to[i] - from[i]) * share;
        return weights;
    }
}
