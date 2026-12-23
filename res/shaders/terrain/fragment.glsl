#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/rock.glsl"

// Defines supplied by TerrainShader:
//   ROCK_LIGHT, ROCK_DARK, DRY_LIGHT, DRY_DARK  (vec3)

// ---- Inputs from vertex shader ---------------------------------------

in vec3  vRelPos;       // camera-relative, world axes
in vec3  vNormal;       // smooth
in vec3  vSoil;         // gamma-encoded and used as it is: the pipeline has no gamma step
in float vRock;
in float vDamp;         // of the climate, 0 to 1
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
    vec3 n = normalize(vNormal);

    // Metres of ground that one pixel covers: noise finer than a few pixels would only sparkle.
    float pixel = length(fwidth(vWorldXZ));
    // Of the surface itself, which on a steep slope is far more than its shadow on the map.
    float reach = max(length(dFdx(vRelPos)), length(dFdy(vRelPos)));
    float broad = valueNoise(vWorldXZ / 14.0) - 0.5;
    float fine  = (valueNoise(vWorldXZ / 5.0 + 37.0) - 0.5) * (1.0 - smoothstep(1.2, 2.5, pixel));

    // ---- Rock or soil ---------------------------------------------------
    // Decided by the smooth normal, never by the flat one of the triangle, and pushed about by noise so that the
    // border does not follow the grid.  Where there is rock under the soil, slopes over about 25 degrees show it;
    // elsewhere only over about 50.
    float level      = n.y + 0.09 * broad + 0.03 * fine;
    float bare       = clamp(vRock + (0.6 * broad + 0.3 * fine) * vRock * (1.0 - vRock) * 4.0, 0.0, 1.0);
    float rockAmount = max(1.0 - smoothstep(0.61, 0.69, level),
                           bare * (1.0 - smoothstep(0.87, 0.95, level)));
    // Where the rock is all but bare it breaks through in patches on level ground too: behind rims and along crests.
    float patches    = smoothstep(0.54, 0.62, valueNoise(vWorldXZ / 9.0 + 71.0) + 0.25 * fine);
    rockAmount       = max(rockAmount, patches * smoothstep(0.85, 0.98, bare));
    // None under water, where it would grey the steep reefs. The foot of a sea cliff just under the surface keeps it.
    rockAmount *= smoothstep(-2.5, -0.5, vHeight);

    float grain = valueNoise(vWorldXZ / 4.0);
    vec3  soil  = vSoil * (0.92 + 0.16 * grain);
    vec3  lit   = sunAndSky(n, 1.0) * soil;

    if (rockAmount > 0.0) {
        // With the same chips, cracks and light as the rocks that lie on it.
        vec3  world = vec3(vWorldXZ.x, vHeight, vWorldXZ.y);
        vec3  shade;
        // Mostly the light of the triangle itself, or the smoothed normals would wash the edges of the faces out
        vec3  facet  = normalize(cross(dFdx(vRelPos), dFdy(vRelPos)));
        vec3  hard   = normalize(mix(n, dot(facet, n) < 0.0 ? -facet : facet, 0.7));
        vec3  broken = rockDetail(world, ivec3(0), hard, reach, 0.8, shade);
        // Walls darker than ledges and each side its own tone, so that faces stay apart even with the sun behind.
        float face   = 0.5 + 0.6 * (hard.y - 0.55) + 0.3 * dot(hard.xz, vec2(0.8, -0.6));
        vec3  rock   = rockColour(face + 0.1 * (grain - 0.5), world, vDamp) * shade;
        lit = mix(lit, rockLight(broken, 1.0) * rock, rockAmount);
    }

    // ---- Atmospheric haze -----------------------------------------------
    float haze   = 1.0 - exp(-max(0.0, vDepth - uHazeStart) * uHazeDensity);
    vec3  result = mix(lit, horizonColor(uTimeOfDay), clamp(haze, 0.0, 1.0));

    outColor = vec4(result, 1.0);
}
