package Ross.Modules.rock;

/**
 * A finished rock at one level of detail. Holds no OpenGL objects.
 *
 * <p>Meshes from {@link RockLibrary} have their origin in the middle of the footprint: x and z are 0 halfway across the
 * rock and y is 0 at its lowest point, the same for every level of detail. Those of {@link RockGenerator} keep the
 * origin of the shape, which lies a little above the lowest point.
 * A plate is the exception in both, see {@link RockKind.Form#PLATE}.
 *
 * <p>Where {@link RockLibrary} has a sharp edge, the vertices along it are repeated with a normal for each side, so
 * neighbouring triangles meet in the same positions without sharing indices.
 *
 * @param positions x, y, z per vertex, in metres; y is up and 0 is the foot of the rock, see above
 * @param normals   x, y, z per vertex, of length 1
 * @param broken    per vertex, 0 in the middle of a large flat face to 1 along ledges, edges and clefts; about .3 at
 *                  least on a rounded, weathered rock. It says how rough to make the surface, and nothing of its colour
 * @param indices   three per triangle, anticlockwise seen from outside
 * @param cell      metres between the points it was made from, which is the smallest thing it can show
 */
public record RockMesh(
        float[] positions,
        float[] normals,
        float[] broken,
        int[]   indices,
        double  cell) {

    public int vertices()  { return positions.length / 3; }
    public int triangles() { return indices.length / 3; }
}
