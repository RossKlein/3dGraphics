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
 * edge is lit as an edge. The meshes are therefore closed by position rather than by index.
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
    /** Faces that meet at more than this angle, as its cosine, do not share a normal. */
    private static final double CREASE = .8;
    /** The same for plates, which are flat faces that meet in hard edges. */
    private static final double PLATE_CREASE = .93;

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
        RockMesh finest = coloured(rock, first.mesh(0), rock.grid().cell() * finer);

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
                    meshes[level] = new RockMesh(before.positions().clone(), before.normals(), before.tone(),
                            before.crack(), before.open(), before.indices(), cell);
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
        if (plate) move(meshes, new float[] {0, (float) PlateShape.MIDDLE, 0});
        else centre(meshes);
        for (int level = 0; level < levels; level++) meshes[level] = creased(meshes[level], plate ? PLATE_CREASE : CREASE);
        return meshes;
    }

    /** Whether a level holds as much as the finest, near enough not to be seen to shrink or swell. */
    private static boolean holdsAbout(RockMesh mesh, double wanted) {
        double share = volume(mesh) / wanted;
        return share > 1 - VOLUME_PLAY && share < 1 + VOLUME_PLAY;
    }

    /**
     * The rock sampled on a coarse grid with only its main clefts, simplified and coloured, to make the far levels
     * from. The many grooves of the finest level cannot be taken down to a hundred triangles without folding into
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
        return coloured(rock, simplifier.mesh(0), rock.grid().cell());
    }

    /** A simplified surface of a sampled rock, with its normals, colours and openness, and the given cell. */
    private static RockMesh coloured(RockGenerator.Sampled rock, RockMesh shaped, double cell) {
        double[] positions = new double[shaped.positions().length];
        for (int i = 0; i < positions.length; i++) positions[i] = shaped.positions()[i];
        RockMesh mesh = rock.mesh(positions, shaped.indices());
        return withCell(mesh, cell);
    }

    private static RockMesh withCell(RockMesh mesh, double cell) {
        return new RockMesh(mesh.positions(), mesh.normals(), mesh.tone(), mesh.crack(), mesh.open(), mesh.indices(),
                cell);
    }

    /** The sampled surface as a mesh without normals or colours, for simplifying. */
    private static RockMesh bare(RockGenerator.Sampled rock) {
        double[] from = rock.surface().positions();
        float[] positions = new float[from.length];
        for (int i = 0; i < from.length; i++) positions[i] = (float) from[i];
        int vertices = from.length / 3;
        float[] none = new float[vertices];
        return new RockMesh(positions, new float[from.length], none, none, none, rock.surface().indices(),
                rock.grid().cell());
    }

    // ---------- sharp edges ----------

    /**
     * Repeats each vertex once for every side of the sharp edges through it: the triangles around a vertex fall into
     * runs, each joined to the next across an edge that is not sharp, and every run gets the vertex with its own normal.
     */
    private static RockMesh creased(RockMesh mesh, double crease) {
        int vertices = mesh.vertices(), triangles = mesh.triangles();
        int[] indices = mesh.indices();
        float[] pos = mesh.positions();

        double[] area = new double[triangles * 3], unit = new double[triangles * 3];
        int[] start = new int[vertices + 1];
        for (int t = 0; t < triangles; t++) {
            int a = indices[t * 3] * 3, b = indices[t * 3 + 1] * 3, c = indices[t * 3 + 2] * 3;
            double ux = pos[b] - pos[a], uy = pos[b + 1] - pos[a + 1], uz = pos[b + 2] - pos[a + 2];
            double vx = pos[c] - pos[a], vy = pos[c + 1] - pos[a + 1], vz = pos[c + 2] - pos[a + 2];
            area[t * 3]     = uy * vz - uz * vy;
            area[t * 3 + 1] = uz * vx - ux * vz;
            area[t * 3 + 2] = ux * vy - uy * vx;
            double length = Math.sqrt(area[t * 3] * area[t * 3] + area[t * 3 + 1] * area[t * 3 + 1]
                    + area[t * 3 + 2] * area[t * 3 + 2]);
            for (int i = 0; i < 3 && length > 0; i++) unit[t * 3 + i] = area[t * 3 + i] / length;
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
            int[] run = new int[count];
            for (int i = 0; i < count; i++) run[i] = i;
            for (int i = 0; i < count; i++) {
                int s = around[from + i] / 3;
                for (int j = i + 1; j < count; j++) {
                    int t = around[from + j] / 3;
                    double cos = unit[s * 3] * unit[t * 3] + unit[s * 3 + 1] * unit[t * 3 + 1]
                            + unit[s * 3 + 2] * unit[t * 3 + 2];
                    if (cos > crease && sharesEdge(indices, s, t, v)) run[find(run, i)] = find(run, j);
                }
            }
            int[] copy = new int[count];
            Arrays.fill(copy, -1);
            double[] sum = new double[count * 3];
            for (int i = 0; i < count; i++) {
                int root = find(run, i), t = around[from + i] / 3;
                if (copy[root] < 0) {
                    copy[root] = made;
                    source[made++] = v;
                }
                for (int d = 0; d < 3; d++) sum[root * 3 + d] += area[t * 3 + d];
                result[around[from + i]] = copy[root];
            }
            for (int root = 0; root < count; root++) {
                if (copy[root] < 0) continue;
                double length = Math.sqrt(sum[root * 3] * sum[root * 3] + sum[root * 3 + 1] * sum[root * 3 + 1]
                        + sum[root * 3 + 2] * sum[root * 3 + 2]);
                for (int d = 0; d < 3; d++) {
                    normals[copy[root] * 3 + d] = length == 0 ? d == 1 ? 1 : 0 : (float) (sum[root * 3 + d] / length);
                }
            }
        }

        float[] positions = new float[made * 3];
        float[] tone = new float[made], crack = new float[made], open = new float[made];
        for (int i = 0; i < made; i++) {
            System.arraycopy(pos, source[i] * 3, positions, i * 3, 3);
            tone[i]  = mesh.tone()[source[i]];
            crack[i] = mesh.crack()[source[i]];
            open[i]  = mesh.open()[source[i]];
        }
        return new RockMesh(positions, Arrays.copyOf(normals, made * 3), tone, crack, open, result, mesh.cell());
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
        float[] positions = new float[kept * 3], normals = new float[kept * 3];
        float[] tone = new float[kept], crack = new float[kept], open = new float[kept];
        for (int v = 0; v < vertices; v++) {
            int to = map[v];
            if (to < 0) continue;
            System.arraycopy(mesh.positions(), v * 3, positions, to * 3, 3);
            System.arraycopy(mesh.normals(), v * 3, normals, to * 3, 3);
            tone[to]  = mesh.tone()[v];
            crack[to] = mesh.crack()[v];
            open[to]  = mesh.open()[v];
        }
        int[] joined = Arrays.stream(indices).map(v -> map[v]).filter(v -> v >= 0).toArray();
        return new RockMesh(positions, normals, tone, crack, open, joined, mesh.cell());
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
