package Ross.Modules.scatter;

/** Which square of a layer: column {@code x} and row {@code z} of the squares, {@link Layer#tile} metres a side. */
public record SquareKey(Layer layer, int x, int z) {

    /** World position of its corner with the least x and z, in metres. */
    public double minX() { return (double) x * layer.tile(); }
    public double minZ() { return (double) z * layer.tile(); }
}
