#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/shadow.glsl"
#include "common/rock.glsl"
#include "common/landscape.glsl"
#include "common/ground.glsl"
#include "common/soil.glsl"

// Defines supplied by TerrainShader:
//   ROCK_LIGHT, ROCK_DARK, DRY_LIGHT, DRY_DARK  (vec3)

// ---- Inputs from vertex shader ---------------------------------------

in vec3  vRelPos;       // camera-relative, world axes
in vec3  vNormal;       // smooth
in vec2  vCell;         // in the ring's cells
flat in int vRing;
in float vRock;
in float vDamp;         // of the climate, 0 to 1
in vec2  vWorldXZ;      // metres
in float vHeight;       // metres above sea level
in float vDepth;

out vec4 outColor;

// ---- Main -----------------------------------------------------------

void main() {
    vec3 n = normalize(vNormal);

    // Metres of ground that one pixel covers: noise finer than a few pixels would only sparkle.
    float pixel = length(fwidth(vWorldXZ));
    // Of the surface itself, which on a steep slope is far more than its shadow on the map.
    float reach = max(length(dFdx(vRelPos)), length(dFdy(vRelPos)));
    vec3 facet = normalize(cross(dFdx(vRelPos), dFdy(vRelPos)));
    sunReach = sunShadow(vRelPos, dot(facet, vRelPos) > 0.0 ? -facet : facet);
    float footprint = max(length(dFdx(vRelPos.xz)), length(dFdy(vRelPos.xz)));
    Soil  soil = soilAt(soilPlace(vRing, vCell), n, vDamp, footprint);
    vec3 lit   = landscape(vec3(vWorldXZ.x, vHeight, vWorldXZ.y), n, dot(facet, n) < 0.0 ? -facet : facet,
                           soil.colour, soil.normal, vRock, vDamp, pixel, reach);

    // ---- Atmospheric haze -----------------------------------------------
    float haze   = 1.0 - exp(-max(0.0, vDepth - uHazeStart) * uHazeDensity);
    vec3  result = mix(lit, horizonColor(uTimeOfDay), clamp(haze, 0.0, 1.0));

    outColor = vec4(result, 1.0);
}
