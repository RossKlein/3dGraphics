package Ross.Modules.tree;

import Ross.Modules.texture.Noise;

/**
 * A round piece of wood along a curve: a limb, a twig, a root, a liana.
 *
 * @param at     points along its middle
 * @param radius metres at each of them
 */
public record Limb(V[] at, double[] radius) {

    public double length() {
        double sum = 0;
        for (int i = 1; i < at.length; i++) sum += at[i].to(at[i - 1]);
        return sum;
    }

    /** The point at a share of the way along it. */
    public V point(double t) {
        double k = Math.max(0, Math.min(1, t)) * (at.length - 1);
        int    i = Math.min(at.length - 2, (int) k);
        return at[i].plus(at[i + 1].minus(at[i]), k - i);
    }

    public double radius(double t) {
        double k = Math.max(0, Math.min(1, t)) * (at.length - 1);
        int    i = Math.min(at.length - 2, (int) k);
        return radius[i] + (radius[i + 1] - radius[i]) * (k - i);
    }

    public V direction(double t) {
        int i = Math.min(at.length - 2, (int) (Math.max(0, Math.min(1, t)) * (at.length - 1)));
        return at[i + 1].minus(at[i]).unit();
    }

    /** The same with only every so many of its points. */
    Limb coarse(int every) {
        int      n = Math.max(2, (at.length - 1 + every - 1) / every);
        V[]      less = new V[n + 1];
        double[] thick = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            int k = (int) Math.round(i * (at.length - 1.0) / n);
            less[i]  = at[k];
            thick[i] = radius[k];
        }
        return new Limb(less, thick);
    }

    /**
     * This with a tail before its foot, which runs down along the wood that it comes from and into it: a limb that only
     * stuck in it would look put on.
     *
     * @param from   the end of the tail, metres of whose radius is nearly nothing
     * @param middle a point between, for the bend
     */
    Limb tailed(V from, V middle) {
        int      n = 9;
        V[]      all = new V[at.length + n];
        double[] thick = new double[all.length];
        for (int i = 0; i < n; i++) {
            double s = i / (double) n;
            all[i]   = from.times((1 - s) * (1 - s)).plus(middle, 2 * s * (1 - s)).plus(at[0], s * s);
            thick[i] = radius[0] * (.12 + .88 * Noise.smooth(0, 1, (float) s));
        }
        System.arraycopy(at, 0, all, n, at.length);
        System.arraycopy(radius, 0, thick, n, at.length);
        return new Limb(all, thick);
    }

    /**
     * Its bark as a tube. The bark does not fit round it a whole number of times, so along its underside two ends of it run
     * into each other.
     *
     * @param sides   of its cross-section
     * @param offset  metres round and along that its bark is moved, so that no two show the same
     * @param shaded  metres from its foot that lie in the shade of a fork
     * @param uneven  how far its surface strays from round, the same way
     */
    void mesh(TreeMesh mesh, int sides, double offset, double shaded, double uneven, int seed) {
        double along = 0;
        V      top   = null;
        int    before = -1;
        for (int i = 0; i < at.length; i++) {
            V way = (i == 0 ? at[1].minus(at[0]) : i == at.length - 1 ? at[i].minus(at[i - 1]) : at[i + 1].minus(at[i - 1])).unit();
            if (i > 0) along += at[i].to(at[i - 1]);
            // carried on from ring to ring, so that the bark does not turn round it
            top = (top == null ? V.UP : top).square(way);
            V      side  = way.cross(top);
            double r     = radius[i], round = 2 * Math.PI * r;
            double open  = shaded == 0 ? 1 : 1 - .35 * Math.exp(-Math.pow((along - shaded) / (.35 * shaded), 2));
            int    first = mesh.vertexCount();
            for (int k = 0; k <= sides; k++) {
                double turn = k / (double) sides - .5, angle = 2 * Math.PI * turn;
                V      out  = top.times(Math.cos(angle)).plus(side, Math.sin(angle));
                double lump = uneven == 0 ? 0 : uneven * Noise.fbm((float) (turn + .5), (float) (along / 16), 3, 24, 3, .5f, seed);
                double s    = turn * round;
                mesh.vertex(at[i].plus(out, r * (1 + lump)), out, offset + s, offset * 1.7 + along,
                        offset + (turn > 0 ? s - round : s + round), k == 0 || k == sides ? .5 : 0, open);
            }
            if (before >= 0) for (int k = 0; k < sides; k++) mesh.quad(before + k, first - before);
            before = first;
        }
    }
}