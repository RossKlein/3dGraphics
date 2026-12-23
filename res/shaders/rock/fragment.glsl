#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"

// Defines supplied by RockShader:
//   ROCK_LIGHT, ROCK_DARK, SAND, TEAL  (vec3)

// ---- Inputs from vertex shader ---------------------------------------

in vec3  vRelPos;       // camera-relative, world axes
in vec3  vNormal;
in vec3  vLocal;        // metres in the mesh's own space
in vec3  vSurface;      // tone, crack, open
in float vDepth;

layout(location = 2) uniform mat3  rockTurn;
layout(location = 3) uniform float flatTint;    // 0 = rock, 1 = plain sand, 2 = plain teal

out vec4 outColor;

// ---- Value noise ----------------------------------------------------
// Hashes whole cell numbers as integers, as the terrain shader does.

float hash(ivec3 cell) {
    uint n = uint(cell.x) * 1597334677u ^ uint(cell.y) * 3812015801u ^ uint(cell.z) * 2798796415u;
    n = (n ^ (n >> 15u)) * 2246822519u;
    return float(n >> 8u) / 16777216.0;
}

// x: in [0, 1), one random value per unit cell, smoothly blended.  yzw: its gradient.
vec4 valueNoise(vec3 p) {
    vec3  corner = floor(p);
    ivec3 c      = ivec3(corner);
    vec3  f      = p - corner;
    vec3  u      = f * f * (3.0 - 2.0 * f);
    vec3  du     = 6.0 * f * (1.0 - f);

    float v000 = hash(c);
    float v100 = hash(c + ivec3(1, 0, 0));
    float v010 = hash(c + ivec3(0, 1, 0));
    float v110 = hash(c + ivec3(1, 1, 0));
    float v001 = hash(c + ivec3(0, 0, 1));
    float v101 = hash(c + ivec3(1, 0, 1));
    float v011 = hash(c + ivec3(0, 1, 1));
    float v111 = hash(c + ivec3(1, 1, 1));

    // The blend written out as a polynomial in u, which is easy to differentiate.
    float kx   = v100 - v000;
    float ky   = v010 - v000;
    float kz   = v001 - v000;
    float kxy  = v000 - v100 - v010 + v110;
    float kyz  = v000 - v010 - v001 + v011;
    float kzx  = v000 - v100 - v001 + v101;
    float kxyz = -v000 + v100 + v010 - v110 + v001 - v101 - v011 + v111;

    float value = v000 + kx * u.x + ky * u.y + kz * u.z
                + kxy * u.x * u.y + kyz * u.y * u.z + kzx * u.z * u.x + kxyz * u.x * u.y * u.z;
    vec3 gradient = du * vec3(kx + kxy * u.y + kzx * u.z + kxyz * u.y * u.z,
                              ky + kyz * u.z + kxy * u.x + kxyz * u.z * u.x,
                              kz + kzx * u.x + kyz * u.y + kxyz * u.x * u.y);
    return vec4(value, gradient);
}

// ---- Grain -----------------------------------------------------------
// Lumps too small for the triangles, which only bend the normal.

// The slope of one octave of lumps, fading out before they get smaller than two pixels so that they do not sparkle.
vec3 grainSlope(float size, float height, float pixel) {
    float fade = 1.0 - smoothstep(0.25 * size, 0.5 * size, pixel);
    if (fade <= 0.0) return vec3(0.0);
    return valueNoise(vLocal / size).yzw * (fade * height / size);
}

// ---- Main -----------------------------------------------------------

void main() {
    vec3  n    = normalize(vNormal);
    float open = vSurface.z;
    vec3  baseColor;

    if (flatTint > 0.5) {
        baseColor = flatTint > 1.5 ? TEAL : SAND;
    } else {
        // Metres of surface that one pixel covers.
        float pixel = max(length(dFdx(vLocal)), length(dFdy(vLocal)));
        vec3  slope = rockTurn * (grainSlope(0.35, 0.09, pixel) + grainSlope(0.12, 0.03, pixel));
        // Only the part along the surface tilts the normal.
        n = normalize(n - (slope - dot(slope, n) * n));

        float shade = 0.94 + 0.12 * valueNoise(vLocal / 3.0).x;
        baseColor = mix(ROCK_DARK, ROCK_LIGHT, vSurface.x) * pow(1.0 - 0.62 * vSurface.y, 1.0 / 2.2) * shade;
    }

    vec3 lit = sunAndSky(n, open) * baseColor;

    // ---- Atmospheric haze -----------------------------------------------
    float haze   = 1.0 - exp(-max(0.0, vDepth - uHazeStart) * uHazeDensity);
    vec3  result = mix(lit, horizonColor(uTimeOfDay), clamp(haze, 0.0, 1.0));

    outColor = vec4(result, 1.0);
}
