#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"

// Defines supplied by TerrainShader:
//   ROCK_LIGHT, ROCK_DARK, ROCK_WET  (vec3)

// ---- Inputs from vertex shader ---------------------------------------

in vec3  vRelPos;       // camera-relative, world axes
in vec3  vNormal;       // smooth
in vec3  vSoil;         // gamma-encoded and used as it is: the pipeline has no gamma step
in float vRock;
in vec2  vWorldXZ;      // metres
in float vHeight;       // metres above sea level
in float vDepth;

out vec4 outColor;

// ---- Value noise ----------------------------------------------------
// Hashes whole cell numbers as integers: the usual fract(sin()) hash breaks down far from the origin.

float hash(ivec2 cell) {
    uint n = uint(cell.x) * 1597334677u ^ uint(cell.y) * 3812015801u;
    n = (n ^ (n >> 15u)) * 2246822519u;
    return float(n >> 8u) / 16777216.0;
}

// In [0, 1), one random value per unit cell, smoothly blended.
float valueNoise(vec2 p) {
    vec2  corner = floor(p);
    ivec2 c      = ivec2(corner);
    vec2  f      = p - corner;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(c),               hash(c + ivec2(1, 0)), f.x),
               mix(hash(c + ivec2(0, 1)), hash(c + ivec2(1, 1)), f.x), f.y);
}

// ---- Main -----------------------------------------------------------

void main() {
    vec3 smoothN = normalize(vNormal);
    // The flat normal of the triangle itself, which keeps cliffs crisp.
    vec3 facetN  = normalize(cross(dFdx(vRelPos), dFdy(vRelPos)));
    if (facetN.y < 0.0) facetN = -facetN;

    // Where there is rock under the soil, slopes over about 25 degrees show it; elsewhere only over about 50.
    float rockAmount = max(1.0 - smoothstep(0.60, 0.72, smoothN.y),
                           vRock * (1.0 - smoothstep(0.85, 0.97, facetN.y)));

    float grain = valueNoise(vWorldXZ / 4.0);

    // ---- Rock: level strata, dark and wet just above the sea ------------
    // Layers of uneven thickness.  They fade out before they get thinner than a pixel or two.
    float bend   = 9.0 * valueNoise(vWorldXZ / 80.0);
    float thick  = valueNoise(vec2((vHeight + bend) / 7.0, 0.5));
    float thin   = valueNoise(vec2((vHeight + bend) / 1.7, 7.5));
    float strata = mix(0.65 * thick + 0.35 * thin, 0.5, smoothstep(150.0, 1500.0, vDepth));
    vec3  rock = mix(ROCK_LIGHT, ROCK_DARK, clamp(strata * 1.2 - 0.25 + 0.3 * grain, 0.0, 1.0));
    float wet  = 1.0 - smoothstep(0.5, 6.0, vHeight);
    rock = mix(rock, ROCK_WET, 0.8 * wet);

    vec3 soil      = vSoil * (0.92 + 0.16 * grain);
    vec3 baseColor = mix(soil, rock, rockAmount);

    // ---- Lighting -------------------------------------------------------
    // Far rings have few points on a cliff face, and their facets would show as regular flutes.
    float crisp   = rockAmount * mix(1.0, 0.35, smoothstep(100.0, 300.0, vDepth));
    vec3  n       = normalize(mix(smoothN, facetN, crisp));
    float ambient = 0.28 + 0.12 * n.y;
    float diffuse = max(dot(n, uSunDir), 0.0) * 0.72;
    vec3  lit     = (ambient + diffuse) * baseColor;

    // ---- Atmospheric haze -----------------------------------------------
    float haze   = 1.0 - exp(-max(0.0, vDepth - uHazeStart) * uHazeDensity);
    vec3  result = mix(lit, horizonColor(uTimeOfDay), clamp(haze, 0.0, 1.0));

    outColor = vec4(result, 1.0);
}
