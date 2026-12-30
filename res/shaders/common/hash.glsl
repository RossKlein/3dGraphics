// A random number in [0, 1) for a whole cell.  Hashes cell numbers as integers: the usual fract(sin()) hash breaks down
// far from the origin.

float rockHash(ivec3 cell) {
    uint n = uint(cell.x) * 1597334677u ^ uint(cell.y) * 3812015801u ^ uint(cell.z) * 2798796415u;
    n = (n ^ (n >> 15u)) * 2246822519u;
    return float(n >> 8u) / 16777216.0;
}
