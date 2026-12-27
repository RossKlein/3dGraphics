// Where the ground is bare rock, for the ground itself and for what grows on the rest of it.

// ---- Value noise ----------------------------------------------------
// Hashes whole cell numbers as integers: the usual fract(sin()) hash breaks down far from the origin.

float landHash(ivec2 cell) {
    uint n = uint(cell.x) * 1597334677u ^ uint(cell.y) * 3812015801u;
    n = (n ^ (n >> 15u)) * 2246822519u;
    return float(n >> 8u) / 16777216.0;
}

// In [0, 1), one random value per unit cell, smoothly blended.
float landNoise(vec2 p) {
    vec2  corner = floor(p);
    ivec2 c      = ivec2(corner);
    vec2  f      = p - corner;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(landHash(c),               landHash(c + ivec2(1, 0)), f.x),
               mix(landHash(c + ivec2(0, 1)), landHash(c + ivec2(1, 1)), f.x), f.y);
}

// ---- Rock or soil ---------------------------------------------------

// How much of a point is rock and not soil.  world is in metres, y above sea level; n is the smooth normal; rock is how
// bare the ground is; pixel is the metres of map that one pixel covers.
float bareRock(vec3 world, vec3 n, float rock, float pixel) {
    float broad = landNoise(world.xz / 14.0) - 0.5;
    float fine  = (landNoise(world.xz / 5.0 + 37.0) - 0.5) * (1.0 - smoothstep(1.2, 2.5, pixel));

    // Decided by the smooth normal, never by the flat one of the triangle, and pushed about by noise so that the
    // border does not follow the grid.  Where there is rock under the soil, slopes over about 25 degrees show it;
    // elsewhere only over about 50.
    float level      = n.y + 0.09 * broad + 0.03 * fine;
    float bare       = clamp(rock + (0.6 * broad + 0.3 * fine) * rock * (1.0 - rock) * 4.0, 0.0, 1.0);
    float rockAmount = max(1.0 - smoothstep(0.61, 0.69, level),
                           bare * (1.0 - smoothstep(0.87, 0.95, level)));
    // Where the rock is all but bare it breaks through in patches on level ground too: behind rims and along crests.
    float patches    = smoothstep(0.54, 0.62, landNoise(world.xz / 9.0 + 71.0) + 0.25 * fine);
    rockAmount       = max(rockAmount, patches * smoothstep(0.85, 0.98, bare));
    // None under water, where it would grey the steep reefs. The foot of a sea cliff just under the surface keeps it.
    return rockAmount * smoothstep(-2.5, -0.5, world.y);
}
