// How the terrain colours and lights its ground, shared with what has to run into it without a seam.
// Needs common/frame.glsl, common/light.glsl and common/rock.glsl.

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

// The mottling of soil.
float landGrain(vec2 worldXZ) {
    return landNoise(worldXZ / 4.0);
}

// ---- The ground -----------------------------------------------------

const float GROUND_BROKEN = 0.5;    // how broken bare rock is, between a flat face and an edge
const int   GROUND_SEED   = 57;

// The colour of a point of ground in the light, before haze.
//
// world is in metres, y above sea level; n is the smooth normal and facet that of the triangle; soil and soilNormal are
// those of common/soil.glsl and rock is how bare the ground is; pixel is the metres of map that one pixel covers, reach
// those of the surface.
vec3 landscape(vec3 world, vec3 n, vec3 facet, vec3 soil, vec3 soilNormal, float rock, float damp, float pixel,
               float reach) {
    float broad = landNoise(world.xz / 14.0) - 0.5;
    float fine  = (landNoise(world.xz / 5.0 + 37.0) - 0.5) * (1.0 - smoothstep(1.2, 2.5, pixel));

    // ---- Rock or soil ---------------------------------------------------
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
    rockAmount *= smoothstep(-2.5, -0.5, world.y);

    float grain = landGrain(world.xz);
    vec3  lit   = sunAndSky(soilNormal, 1.0) * soil;

    if (rockAmount > 0.0) {
        // With the same blocks, colour and light as the rocks that lie on it, their beds level here.
        // Mostly the light of the triangle itself, or the smoothed normals would wash the edges of the faces out
        vec3  hard  = normalize(mix(n, facet, 0.7));
        float side  = 1.0 - smoothstep(0.6, 0.9, abs(hard.y));
        float rise  = sunRise(vec3(0.0, 1.0, 0.0) - hard * hard.y, hard);
        float sun;
        vec3  slope = rockSheets(world, GROUND_SEED, reach, side, mix(QUIET, 1.0, GROUND_BROKEN) * mix(0.6, 1.0, side),
                                 GROUND_BROKEN, vec3(0.0), rise, sun);
        vec3  broken = normalize(hard + slope - dot(slope, hard) * hard);
        lit = mix(lit, sunAndSky(broken, sun) * rockColour(damp, 0.0, world.y), rockAmount);
    }
    return lit;
}
