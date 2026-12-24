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
 * @param tone      per vertex, 0 for soft dark layers to 1 for hard light ones
 * @param crack     per vertex, 0 on open faces to 1 deep in a crack
 * @param open      per vertex, how much of the sky and surroundings it sees: 0 for none, 1 for a point on a flat plain
 * @param indices   three per triangle, anticlockwise seen from outside
 * @param cell      metres between the points it was made from, which is the smallest thing it can show
 */
public record RockMesh(
        float[] positions,
        float[] normals,
        float[] tone,
        float[] crack,
        float[] open,
        int[]   indices,
        double  cell) {

    public int vertices()  { return positions.length / 3; }
    public int triangles() { return indices.length / 3; }
}
