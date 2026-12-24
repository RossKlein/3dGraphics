package Ross.Modules.rock;

import java.util.Arrays;
import java.util.function.BooleanSupplier;

/**
 * The meshes of a world's rocks, every level of detail of each.
 *
 * <p>The rock noise is sampled on a grid finer than the size class asks for, and {@link MeshSimplifier} brings that
 * down to the triangles the class can afford: they then lie where the edges are, which a coarse grid would have rounded
 * off. Each further level has a quarter of the triangles of the one before; the far ones are made from a coarse sample
 * of the rock of their own. A few dozen triangles cut across
 * bumps and lose volume with it, so such a level is grown until it holds as much as the finest, or nearly. Last, where
 * two faces meet at a sharp angle the vertices on the edge are repeated, one with the normal of each side, so that the
 * edge is lit as an edge. The meshes are therefore closed by position rather than by index. Every level then reads how
 * broken it is from the finest sample, so that they agree.
 *
 * <p>Safe to call from several threads at once.
 */
public final class RockLibrary {

    /** The fewest grid cells along the longest side that a level is made for. */
    private static final int COARSEST = 5;
    /** Below this a rock stops looking like itself. */
    private static final int FEWEST_TRIANGLES = 96;
    /** From this level on the rock is sampled afresh, coarsely: see {@link #far}. */
    private static final int FAR = 2;
    /** Grid cells along the longest side for that, at least and at most. */
    private static final int FAR_COARSEST = 16, FAR_FINEST = 32;
    /** How far a coarse level may be grown to win back volume, which also widens its outline. */
    private static final double MAX_GROWTH = 1.12;
    /** Share of the volume of the finest level that a further level may be off by. */
    private static final double VOLUME_PLAY = .19;
    /**
     * Faces that meet at more than this angle, as its cosine, do not share a normal: broken rock is flat faces and sharp
     * edges. A rounded one would show as facets at that, and takes the wider angle.
     */
    private static final double CREASE = .94, ROUNDED_CREASE = .85;
    /** A triangle of less than this share of the area of a face beside it is a bevel, and takes that face's normal. */
    private static final double BEVEL = .2;
    /** The most a bevel may be turned from the face it takes after, as the cosine of the angle. */
    private static final double BEVEL_TURN = .35;

    private RockLibrary() { }

    /**
     * How much finer the sampled grid is than the resolution of the size class. The largest classes have fine grids of
     * their own, and sampling them much finer would take longer than all the rest.
     */
    private static double oversampling(RockSize size) {
        return switch (size) {
            case COLOSSAL             -> 1;
            case HUGE                 -> 1.4;
            case LARGE, MEDIUM, SMALL -> 1.5;
        };
    }

    /** Of the finest level of a plate, which is more face than other rocks of its size have. */
    private static final int PLATE_TRIANGLES = 9000;

    /** Of the finest level. */
    private static int triangles(RockSize size) {
        return switch (size) {
            case COLOSSAL -> 8000;
            case HUGE   -> 6000;
            case LARGE  -> 2000;
            case MEDIUM -> 1000;
            case SMALL  -> 400;
        };
    }

    /**
     * All levels of detail of one rock, finest first. There is one for the resolution of its size class and one for
     * each halving of it, and each has the cell of that resolution. The origin of every level is the middle of the
     * footprint of the finest, see {@link RockMesh}; a plate's is where {@link RockKind.Form#PLATE} says.
     *
     * @param cancelled polled now and then; once true the result is null
     */
    public static RockMesh[] make(RockKind kind, BooleanSupplier cancelled) {
        int resolution = kind.size().resolution;
        double finer = oversampling(kind.size());
        RockGenerator.Sampled rock = RockGenerator.sample(kind.settings(), (int) (resolution * finer), false, cancelled);
        if (rock == null) return null;

        MeshSimplifier first = new MeshSimplifier(largestPiece(bare(rock)));
        boolean plate = kind.form() == RockKind.Form.PLATE;
        int most = plate ? PLATE_TRIANGLES : triangles(kind.size());
        first.reduceTo(most);
        RockMesh finest = withCell(first.mesh(0), rock.grid().cell() * finer);

        int levels = 1;
        while (resolution >> levels >= COARSEST) levels++;
        RockMesh[] meshes = new RockMesh[levels];
        meshes[0] = finest;
        MeshSimplifier simplifier = new MeshSimplifier(finest);
        for (int level = 1; level < levels; level++) {
            if (cancelled.getAsBoolean()) return null;
            // a plate is large flat faces already, which simplify as they are; a coarser sample would lose its beds
            if (level == FAR && !plate) {
                RockMesh far = far(kind, most >> 2 * level, cancelled);
                if (far == null) return null;
                simplifier = new MeshSimplifier(far);
            }
            int target = Math.max(FEWEST_TRIANGLES, most >> 2 * level);
            double cell = finest.cell() * (1 << level), wanted = volume(finest);
            simplifier.reduceTo(target);
            meshes[level] = withCell(simplifier.mesh(0), cell);
            // growing a plate would move its front and back off the ground they are measured from
            if (!plate) grow(meshes[level], wanted);
            // the coarse sample, or a few dozen triangles, can miss much of a thin or ragged rock; such a level is made
            // from the one before instead, with as many more triangles as it takes
            while (!holdsAbout(meshes[level], wanted)) {
                RockMesh before = meshes[level - 1];
                if (target >= before.triangles()) {
                    meshes[level] = new RockMesh(before.positions().clone(), before.normals(), before.broken(),
                            before.indices(), cell);
                    simplifier = new MeshSimplifier(before);
                    break;
                } else {
                    simplifier = new MeshSimplifier(before);
                    simplifier.reduceTo(target);
                    meshes[level] = withCell(simplifier.mesh(0), cell);
                    if (!plate) grow(meshes[level], wanted);
                    target *= 2;
                }
            }
        }
        double round = kind.settings().body().round();
        double crease = RockRelief.mix(CREASE, ROUNDED_CREASE, RockRelief.smooth(.2, .4, round));
        Brokenness brokenness = rock.brokenness();
        for (int level = 0; level < levels; level++) {
            RockMesh mesh = creased(meshes[level], crease);
            // read while the mesh still lies where the sample does
            meshes[level] = new RockMesh(mesh.positions(), mesh.normals(),
                    brokenness.of(mesh.positions(), mesh.indices()), mesh.indices(), mesh.cell());
        }
        if (plate) move(meshes, new float[] {0, (float) PlateShape.MIDDLE, 0});
        else centre(meshes);
        return meshes;
    }

    /** Whether a level holds as much as the finest, near enough not to be seen to shrink or swell. */
    private static boolean holdsAbout(RockMesh mesh, double wanted) {
        double share = volume(mesh) / wanted;
        return share > 1 - VOLUME_PLAY && share < 1 + VOLUME_PLAY;
    }

    /**
     * The rock sampled on a coarse grid with only its main clefts and simplified, to make the far levels from. The many grooves of the finest level cannot be taken down to a hundred triangles without folding into
     * shards.
     */
    private static RockMesh far(RockKind kind, int triangles, BooleanSupplier cancelled) {
        RockSettings settings = kind.settings();
        RockSettings.Relief r = settings.relief();
        int resolution = Math.max(FAR_COARSEST, Math.min(FAR_FINEST, kind.size().resolution / 2));
        // only the largest rocks have cells small enough for a cleft not to cut away much of the rock
        double cleft = resolution == FAR_FINEST ? r.crackDepth() : 0;
        settings = settings.withRelief(new RockSettings.Relief(r.bulge(), r.bulgeSize(), r.layer(), r.layerSize(),
                r.tilt(), r.block(), r.blockSize(), r.crackWidth(), cleft, 0, r.grainSize(), r.scale(), r.jointed()));
        RockGenerator.Sampled rock = RockGenerator.sample(settings, resolution, true, cancelled);
        if (rock == null) return null;
        MeshSimplifier simplifier = new MeshSimplifier(largestPiece(bare(rock)));
        simplifier.reduceTo(Math.max(FEWEST_TRIANGLES, triangles));
        return withCell(simplifier.mesh(0), rock.grid().cell());
    }

    private static RockMesh withCell(RockMesh mesh, double cell) {
        return new RockMesh(mesh.positions(), mesh.normals(), mesh.broken(), mesh.indices(), cell);
    }

    /** The sampled surface as a mesh of positions and triangles only, for simplifying. */
    private static RockMesh bare(RockGenerator.Sampled rock) {
        double[] from = rock.surface().positions();
        float[] positions = new float[from.length];
        for (int i = 0; i < from.length; i++) positions[i] = (float) from[i];
        int vertices = from.length / 3;
        return new RockMesh(positions, new float[from.length], new float[vertices], rock.surface().indices(),
                rock.grid().cell());
    }

    // ---------- sharp edges ----------

    /**
     * Repeats each vertex once for every side of the sharp edges through it: the triangles around a vertex fall into
     * runs of nearly one direction, and every run gets the vertex with its own normal. A run is that of its largest
     * face; small bevel triangles beside it take its normal rather than bending it.
     */
    private static RockMesh creased(RockMesh mesh, double crease) {
        int vertices = mesh.vertices(), triangles = mesh.triangles();
        int[] indices = mesh.indices();
        float[] pos = mesh.positions();

        double[] size = new double[triangles], unit = new double[triangles * 3];
        int[] start = new int[vertices + 1];
        for (int t = 0; t < triangles; t++) {
            int a = indices[t * 3] * 3, b = indices[t * 3 + 1] * 3, c = indices[t * 3 + 2] * 3;
            double ux = pos[b] - pos[a], uy = pos[b + 1] - pos[a + 1], uz = pos[b + 2] - pos[a + 2];
            double vx = pos[c] - pos[a], vy = pos[c + 1] - pos[a + 1], vz = pos[c + 2] - pos[a + 2];
            double x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
            size[t] = Math.sqrt(x * x + y * y + z * z);
            if (size[t] > 0) {
                unit[t * 3]     = x / size[t];
                unit[t * 3 + 1] = y / size[t];
                unit[t * 3 + 2] = z / size[t];
            }
            for (int e = 0; e < 3; e++) start[indices[t * 3 + e] + 1]++;
        }
        for (int v = 0; v < vertices; v++) start[v + 1] += start[v];
        int[] around = new int[indices.length];
        int[] filled = new int[vertices];
        for (int corner = 0; corner < indices.length; corner++) {
            int v = indices[corner];
            around[start[v] + filled[v]++] = corner;
        }

        int[] result = new int[indices.length];
        int[] source = new int[indices.length];
        float[] normals = new float[indices.length * 3];
        int made = 0;
        for (int v = 0; v < vertices; v++) {
            int from = start[v], count = start[v + 1] - from;
            int[] face = new int[count];
            for (int i = 0; i < count; i++) face[i] = around[from + i] / 3;
            int[] run = runs(indices, face, v, size, unit, crease);

            double[] sum = new double[count * 3];
            for (int i = 0; i < count; i++) {
                int root = run[i], t = face[i];
                // bevels do not turn the run they belong to; the square lets the large faces decide among the rest
                if (size[t] < BEVEL * size[face[root]]) continue;
                for (int d = 0; d < 3; d++) sum[root * 3 + d] += size[t] * size[t] * unit[t * 3 + d];
            }
            int[] copy = new int[count];
            Arrays.fill(copy, -1);
            for (int i = 0; i < count; i++) {
                int root = run[i];
                if (copy[root] < 0) {
                    copy[root] = made;
                    double length = Math.sqrt(sum[root * 3] * sum[root * 3] + sum[root * 3 + 1] * sum[root * 3 + 1]
                            + sum[root * 3 + 2] * sum[root * 3 + 2]);
                    for (int d = 0; d < 3; d++) {
                        normals[made * 3 + d] = length == 0 ? d == 1 ? 1 : 0 : (float) (sum[root * 3 + d] / length);
                    }
                    source[made++] = v;
                }
                result[around[from + i]] = copy[root];
            }
        }

        float[] positions = new float[made * 3];
        for (int i = 0; i < made; i++) System.arraycopy(pos, source[i] * 3, positions, i * 3, 3);
        return new RockMesh(positions, Arrays.copyOf(normals, made * 3), new float[made], result, mesh.cell());
    }

    /**
     * Sorts the triangles around v into runs: per triangle, the place of the largest of its run. The large faces start
     * runs and spread across edges to those of nearly their direction; then each bevel joins the run beside it that it
     * is turned least from.
     */
    private static int[] runs(int[] indices, int[] face, int v, double[] size, double[] unit, double crease) {
        int count = face.length;
        int[] run = new int[count];
        Arrays.fill(run, -1);
        double largest = 0;
        for (int t : face) largest = Math.max(largest, size[t]);

        for (boolean bevels = false; ; ) {
            // spread the runs there are, the nearest in direction first served by the order of their seeds
            for (boolean grown = true; grown; ) {
                grown = false;
                for (int i = 0; i < count; i++) {
                    if (run[i] >= 0) continue;
                    double best = -2;
                    for (int j = 0; j < count; j++) {
                        if (run[j] < 0 || !sharesEdge(indices, face[i], face[j], v)) continue;
                        int seed = face[run[j]], t = face[i];
                        double cos = unit[seed * 3] * unit[t * 3] + unit[seed * 3 + 1] * unit[t * 3 + 1]
                                + unit[seed * 3 + 2] * unit[t * 3 + 2];
                        boolean bevel = size[t] < BEVEL * size[seed];
                        if (cos > best && (cos > crease || bevel && cos > BEVEL_TURN)) {
                            best = cos;
                            run[i] = run[j];
                            grown = true;
                        }
                    }
                }
            }
            int next = -1;
            for (int i = 0; i < count; i++) {
                if (run[i] < 0 && (bevels || size[face[i]] >= BEVEL * largest)
                        && (next < 0 || size[face[i]] > size[face[next]])) {
                    next = i;
                }
            }
            if (next >= 0) run[next] = next;
            else if (bevels) return run;
            else bevels = true;
        }
    }

    /** Whether two triangles around v have another vertex in common. */
    private static boolean sharesEdge(int[] indices, int s, int t, int v) {
        for (int i = s * 3; i < s * 3 + 3; i++) {
            if (indices[i] == v) continue;
            for (int j = t * 3; j < t * 3 + 3; j++) if (indices[i] == indices[j]) return true;
        }
        return false;
    }

    // ---------- cleaning up ----------

    /** The mesh without anything that is not joined to its largest piece, which would hang in the air. */
    private static RockMesh largestPiece(RockMesh mesh) {
        int vertices = mesh.vertices();
        int[] indices = mesh.indices();
        int[] parent = new int[vertices];
        for (int v = 0; v < vertices; v++) parent[v] = v;
        for (int t = 0; t < indices.length; t += 3) {
            int a = find(parent, indices[t]);
            parent[find(parent, indices[t + 1])] = a;
            parent[find(parent, indices[t + 2])] = a;
        }
        int[] size = new int[vertices];
        int largest = 0;
        for (int v = 0; v < vertices; v++) {
            int root = find(parent, v);
            if (++size[root] > size[largest]) largest = root;
        }
        if (size[largest] == vertices) return mesh;

        int[] map = new int[vertices];
        int kept = 0;
        for (int v = 0; v < vertices; v++) map[v] = find(parent, v) == largest ? kept++ : -1;
        float[] positions = new float[kept * 3];
        for (int v = 0; v < vertices; v++) {
            if (map[v] >= 0) System.arraycopy(mesh.positions(), v * 3, positions, map[v] * 3, 3);
        }
        int[] joined = Arrays.stream(indices).map(v -> map[v]).filter(v -> v >= 0).toArray();
        return new RockMesh(positions, new float[kept * 3], new float[kept], joined, mesh.cell());
    }

    private static int find(int[] parent, int a) {
        while (parent[a] != a) {
            parent[a] = parent[parent[a]];
            a = parent[a];
        }
        return a;
    }

    /** Scales a mesh up, about the middle of its foot, towards the given volume. */
    private static void grow(RockMesh mesh, double wanted) {
        float k = (float) Math.max(1, Math.min(MAX_GROWTH, Math.cbrt(wanted / volume(mesh))));
        float[] box = box(mesh);
        float[] foot = { (box[0] + box[3]) / 2, box[1], (box[2] + box[5]) / 2 };
        float[] positions = mesh.positions();
        for (int i = 0; i < positions.length; i++) positions[i] = foot[i % 3] + (positions[i] - foot[i % 3]) * k;
    }

    /** Cubic metres enclosed by a closed mesh. */
    private static double volume(RockMesh mesh) {
        float[] p = mesh.positions();
        int[] indices = mesh.indices();
        double six = 0;
        for (int t = 0; t < indices.length; t += 3) {
            int a = indices[t] * 3, b = indices[t + 1] * 3, c = indices[t + 2] * 3;
            six += p[a] * ((double) p[b + 1] * p[c + 2] - (double) p[b + 2] * p[c + 1])
                    + p[a + 1] * ((double) p[b + 2] * p[c] - (double) p[b] * p[c + 2])
                    + p[a + 2] * ((double) p[b] * p[c + 1] - (double) p[b + 1] * p[c]);
        }
        return six / 6;
    }

    // ---------- placing ----------

    /** Smallest x, y, z of the vertices and then largest. */
    private static float[] box(RockMesh mesh) {
        float[] box = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE,
                        -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        float[] positions = mesh.positions();
        for (int i = 0; i < positions.length; i++) {
            box[i % 3]     = Math.min(box[i % 3], positions[i]);
            box[i % 3 + 3] = Math.max(box[i % 3 + 3], positions[i]);
        }
        return box;
    }

    /** Moves all levels so that the origin is in the middle of the footprint of the finest, at its lowest point. */
    private static void centre(RockMesh[] meshes) {
        float[] box = box(meshes[0]);
        move(meshes, new float[] { (box[0] + box[3]) / 2, box[1], (box[2] + box[5]) / 2 });
    }

    /** Takes the given point to the origin, in all levels. */
    private static void move(RockMesh[] meshes, float[] shift) {
        for (RockMesh mesh : meshes) {
            float[] positions = mesh.positions();
            for (int i = 0; i < positions.length; i++) positions[i] -= shift[i % 3];
        }
    }
}
