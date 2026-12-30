package Ross.Modules.nest;

import Ross.Modules.tree.V;

/**
 * A nest of twigs with the {@link Egg}s in it: a bowl that is covered with a picture of twigs, and real ones over that.
 *
 * @param bowl  with the eggs. Enough from further off
 * @param twigs all that stand out from it
 */
public record NestModel(NestMesh bowl, NestMesh twigs) {

    /** Rings and corners of a ring, of the bowl and of an egg. */
    private static final int RINGS = 45, SIDES = 72, EGG_RINGS = 40, EGG_SIDES = 56;
    private static final int EGG = 0xF4E4C4;
    /** Metres from the middle within which the bowl is covered as a floor, and from which on as a wall. */
    private static final double FLOOR = .20, WALL = .34;

    /** Takes some hundredths of a second. */
    public static NestModel make(NestSize size) {
        Bowl             bowl = new Bowl(size.times);
        NestMesh.Builder to   = new NestMesh.Builder();
        cover(bowl, to);
        for (Egg egg : Egg.ALL) lay(egg, to);
        return new NestModel(to.build(), Twigs.around(bowl));
    }

    private static void cover(Bowl bowl, NestMesh.Builder to) {
        // Whole tiles round it, about as long as they are wide.
        long   tiles = Math.round(2 * Math.PI * .5 * bowl.times() / NestTexture.WOUND.metres);
        double up    = 0;
        int    first = -1;
        for (int ring = 0; ring <= RINGS; ring++) {
            double along = Bowl.END * ring / RINGS;
            if (ring > 0) up += bowl.at(along, 0).to(bowl.at(Bowl.END * (ring - 1) / RINGS, 0)) / NestTexture.WOUND.metres;
            for (int side = 0; side <= SIDES; side++) {
                double round = 2 * Math.PI * (side % SIDES) / SIDES;
                V      at    = bowl.at(along, round);
                double wall  = Math.max(0, Math.min(1, (Math.hypot(at.x(), at.z()) / bowl.times() - FLOOR) / (WALL - FLOOR)));
                int    corner = to.corner(at, bowl.normal(along, round), 0xFFFFFF, .85, NestMesh.FLOOR + (NestMesh.WALL - NestMesh.FLOOR) * wall,
                        tiles * side / (double) SIDES, up);
                if (first < 0) first = corner;
            }
        }
        to.join(first, RINGS + 1, SIDES + 1);
    }

    private static void lay(Egg egg, NestMesh.Builder to) {
        int first = -1;
        for (int ring = 0; ring <= EGG_RINGS; ring++) {
            // a little away from the ends, where all sides meet
            double down = Math.PI * ring / EGG_RINGS, near = Math.max(.002, Math.min(Math.PI - .002, down));
            for (int side = 0; side <= EGG_SIDES; side++) {
                double round  = 2 * Math.PI * (side % EGG_SIDES) / EGG_SIDES;
                V      normal = egg.shell(near + .001, round).minus(egg.shell(near - .001, round)).cross(egg.shell(near, round + .001).minus(egg.shell(near, round - .001))).unit();
                if (normal.dot(egg.shell(near, round)) < 0) normal = normal.times(-1);
                int corner = to.corner(egg.middle().plus(egg.shell(down, round)), normal, EGG, 1, NestMesh.EGG, 0, 0);
                if (first < 0) first = corner;
            }
        }
        to.join(first, EGG_RINGS + 1, EGG_SIDES + 1);
    }
}
