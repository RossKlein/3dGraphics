package Ross.Modules.tree;

/** Lays pictures of leaves on small bent pieces of mesh. */
final class Leaves {

    private static final int DOME = 4;    // squares across a round bunch
    private static final int LONG = 5;    // and along a frond
    /** How far the rim of a round bunch hangs back, as a share of its size. */
    static final double BULGE = .17;

    /** Where a crown or a plant has its middle: leaves are lit as if they were part of a round thing about it. */
    record Lit(V middle, double open, double tint) { }

    private Leaves() { }

    /**
     * A round bunch, bulging towards the way it faces.
     *
     * @param across a direction that lies in it, for how it is turned
     * @param size   metres across the picture
     */
    static void dome(TreeMesh mesh, int layer, V at, V facing, V across, double size, Lit lit) {
        dome(mesh, layer, at, facing, across, size, lit, DOME, BULGE, 0);
    }

    /**
     * @param squares across it, fewer than usual for what is seen from further off
     * @param bulge   how far its rim hangs back, as a share of its size
     * @param rim     how much lighter its rim is made, as a share: it is painted dark, for what usually lies over it
     */
    static void dome(TreeMesh mesh, int layer, V at, V facing, V across, double size, Lit lit, int squares, double bulge, double rim) {
        V   right = across.square(facing), up = facing.cross(right);
        int first = mesh.vertexCount(), row = squares + 1;
        double side = side(at, facing, lit);
        for (int j = 0; j <= squares; j++) {
            for (int i = 0; i <= squares; i++) {
                double u = i / (double) squares, v = j / (double) squares, x = 2 * u - 1, y = 2 * v - 1;
                V p = at.plus(right, x * size / 2).plus(up, y * size / 2).plus(facing, -bulge * size * (x * x + y * y));
                V n = facing.plus(right, .5 * x).plus(up, .5 * y).unit();
                mesh.vertex(p, blended(p, n.times(side), lit), u, v, layer, lighter(lit.open(), 1 + rim * Math.min(1, x * x + y * y)), lit.tint());
            }
        }
        for (int j = 0; j < squares; j++) {
            for (int i = 0; i < squares; i++) {
                // nothing is painted in the corners
                if ((i == 0 || i == squares - 1) && (j == 0 || j == squares - 1)) {
                    int a = first + j * row + i, b = a + 1, c = a + row, d = c + 1;
                    boolean left = i == 0, low = j == 0;
                    mesh.triangle(left == low ? b : a, left == low ? c : d, left ? (low ? d : b) : (low ? c : a));
                    continue;
                }
                mesh.quad(first + j * row + i, row);
            }
        }
    }

    /** How open to the sky something has to be for so many times the light, by the rule of {@code leaf.glsl}. */
    private static double lighter(double open, double times) { return ((.35 + .65 * open) * times - .35) / .65; }

    /**
     * A picture that grows from the middle of its lower edge, bending as it goes.
     *
     * @param way    in which it starts
     * @param facing the side it shows, about
     * @param droop  radians that it bends away from that side, to its tip
     * @param cup    how far its sides hang, as a share of its size
     */
    static void frond(TreeMesh mesh, int layer, V foot, V way, V facing, double size, double droop, double cup, Lit lit) {
        frond(mesh, layer, foot, way, facing, size, droop, cup, lit, LONG);
    }

    /** @param steps along it, fewer than usual for what is seen from further off */
    static void frond(TreeMesh mesh, int layer, V foot, V way, V facing, double size, double droop, double cup, Lit lit, int steps) {
        way = way.unit();
        V   face = facing.square(way), right = way.cross(face);
        int first = mesh.vertexCount();
        V   at = foot;
        double side = side(foot.plus(way, size / 2), face, lit);
        for (int j = 0; j <= steps; j++) {
            double v = j / (double) steps, bent = droop * v;
            V      n = face.times(Math.cos(bent)).plus(way, Math.sin(bent));
            if (j > 0) {
                double half = droop * (v - .5 / steps);
                at = at.plus(way.times(Math.cos(half)).plus(face, -Math.sin(half)), size / steps);
            }
            for (int i = 0; i < 3; i++) {
                double x = i - 1;
                V p = at.plus(right, x * size / 2).plus(n, -cup * size * Math.abs(x));
                mesh.vertex(p, blended(p, n.plus(right, .5 * x * Math.signum(cup)).unit().times(side), lit), i / 2.0, .004 + .992 * v, layer,
                        lit.open(), lit.tint());
            }
        }
        for (int j = 0; j < steps; j++) for (int i = 0; i < 2; i++) mesh.quad(first + j * 3 + i, 3);
    }

    /** Metres that a strand is at least long. */
    private static final double SHORTEST = .8;
    /** How far the sides of a strand stand back from its middle, as a share of its width: with no fold it would be gone when seen from the side. */
    private static final double FOLD = .28;
    /** Share of a column of the picture that is left out at either side, where the next one shows through from afar. */
    private static final double BETWEEN = .01;

    /**
     * A strand of leaves that hangs straight down, as one strip folded along its middle; as two, one below the other, if it is longer than the
     * picture is high. See {@link Clump#strands}.
     *
     * @param length metres; it is cut to what there is of a strand
     * @param turn   radians, the way that it faces
     * @param wide   metres across a column of the picture, in which the strand has some room
     * @param which  picks one of those that look different
     */
    static void strand(TreeMesh mesh, int layer, V from, double length, double turn, double wide, int which, Lit lit) {
        length = Math.min(length, Clump.STRAND);
        if (length < SHORTEST) return;
        V       face = V.towards(turn, 0), right = V.UP.times(-1).cross(face);
        double  side = side(from.plus(V.UP, -length / 2), face, lit), height = Clump.STRANDS, down = 0;
        boolean mirrored = (which & 1) == 1;
        int     strand = Math.floorMod(which >> 1, Clump.DIFFERENT), first = mesh.vertexCount(), strips = 0;
        while (down < length - 1e-6) {
            // counted from the upper end of a strand of full length
            double upper = Clump.STRAND - length + down;
            int    part  = Math.min(Clump.PARTS - 1, (int) (upper / height + 1e-6));
            double lower = Math.min((part + 1) * height, Clump.STRAND);
            for (int j = 0; j < 2; j++) {
                double at = j == 0 ? upper : lower, v = at / height - part;
                for (int i = 0; i < 3; i++) {
                    double x = i - 1, u = mirrored ? 1 - i / 2.0 : i / 2.0;
                    V p = from.plus(V.UP, -(at - Clump.STRAND + length)).plus(right, x * wide / 2).plus(face, -FOLD * wide * Math.abs(x));
                    mesh.vertex(p, blended(p, face.plus(right, .5 * x).unit().times(side), lit),
                            (strand * Clump.PARTS + part + BETWEEN + (1 - 2 * BETWEEN) * u) / Clump.COLUMNS, .002 + .996 * v, layer, lit.open(), lit.tint());
                }
            }
            down = lower - (Clump.STRAND - length);
            strips++;
        }
        // from the lowest up, by which TreeMesh.strew takes them for one piece and leaves out all of it or nothing
        for (int k = strips - 1; k >= 0; k--) for (int i = 0; i < 2; i++) mesh.quad(first + 6 * k + i, 3);
    }

    /** Flat on the ground, or on whatever is there, its foot towards {@code -way}. */
    static void flat(TreeMesh mesh, int layer, V middle, double turn, double size, double tint) {
        V way = V.towards(turn, 0), right = way.cross(V.UP);
        int first = mesh.vertexCount();
        for (int j = 0; j < 2; j++) {
            for (int i = 0; i < 2; i++) {
                mesh.vertex(middle.plus(right, (i - .5) * size).plus(way, (j - .5) * size), V.UP, i, .004 + .992 * j, layer, 1, tint);
            }
        }
        mesh.quad(first, 2);
    }

    /** As {@link #dome}, but flat, and as a whole lighter by the share {@code more}. */
    static void card(TreeMesh mesh, int layer, V at, V facing, V across, double size, Lit lit, double more) {
        V right = across.square(facing), up = facing.cross(right);
        int first = mesh.vertexCount();
        double side = side(at, facing, lit), open = lighter(lit.open(), 1 + more);
        for (int j = 0; j < 2; j++) {
            for (int i = 0; i < 2; i++) {
                V p = at.plus(right, (i - .5) * size).plus(up, (j - .5) * size);
                V n = facing.plus(right, i - .5).plus(up, j - .5).unit();
                mesh.vertex(p, blended(p, n.times(side), lit), i, j, layer, open, lit.tint());
            }
        }
        mesh.quad(first, 2);
    }

    /** 1 if a piece shows its face to the outside, otherwise -1. One for all of it, or it would have creases. */
    private static double side(V at, V facing, Lit lit) { return facing.dot(at.minus(lit.middle())) < 0 ? -1 : 1; }

    /** The normal it is lit by: more that of the crown than its own, or every piece would show as a flat card. */
    private static V blended(V p, V own, Lit lit) {
        V round = p.minus(lit.middle()).unit();
        return round.plus(own, .8).unit();
    }
}