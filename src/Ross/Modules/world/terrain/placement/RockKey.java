package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockSize;

/** Which square of rocks: column {@code x} and row {@code z} of the squares, {@link RockSize#tile} metres a side. */
public record RockKey(RockSize size, int x, int z) {

    /** World position of its corner with the least x and z, in metres. */
    public double minX() { return (double) x * size.tile; }
    public double minZ() { return (double) z * size.tile; }
}
