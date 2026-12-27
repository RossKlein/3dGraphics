#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/shadow.glsl"
#include "common/rock.glsl"
#include "common/stone.glsl"
#include "common/bare.glsl"
#include "common/landscape.glsl"
#include "common/ground.glsl"
#include "common/soil.glsl"
#include "grass/noise.glsl"
#include "grass/glow.glsl"
#include "grass/crest.glsl"
#include "grass/cover.glsl"

// Defines supplied by TerrainShader:

// ---- Inputs from vertex shader ---------------------------------------

in vec3  vRelPos;       // camera-relative, world axes
in vec3  vNormal;       // smooth
in vec2  vCell;         // in the ring's cells
flat in int vRing;
flat in int vStone;
in float vRock;
in float vDamp;         // of the climate, 0 to 1
in float vLush;         // how well things grow, 0 to 1
in vec2  vWorldXZ;      // metres
in float vHeight;       // metres above sea level
in float vDepth;

out vec4 outColor;

// ---- Main -----------------------------------------------------------

void main() {
    vec3 n = normalize(vNormal);

    // Metres of ground that one pixel covers: noise finer than a few pixels would only sparkle.
    float pixel = length(fwidth(vWorldXZ));
    vec3 facet = normalize(cross(dFdx(vRelPos), dFdy(vRelPos)));
    sunReach = sunShadow(vRelPos, dot(facet, vRelPos) > 0.0 ? -facet : facet);
    float footprint = max(length(dFdx(vRelPos.xz)), length(dFdy(vRelPos.xz)));
    lushHere = vLush;
    awayHere = length(vRelPos);
    SoilPlace place = soilPlace(vRing, vCell, vHeight, dFdx(vRelPos.xz), dFdy(vRelPos.xz));
    Soil  soil  = soilAt(place, n, vDamp, footprint);
    float grass = grassOver(soil, place, n, vRelPos, footprint);
    vec3 lit   = landscape(vec3(vWorldXZ.x, vHeight, vWorldXZ.y), n, dot(facet, n) < 0.0 ? -facet : facet,
                           soil.colour, soil.normal, vRock, vDamp, pixel,
                           vStone, vRelPos, dFdx(vRelPos), dFdy(vRelPos));
    // as much of the blades as is open and thin, on the whole
    if (grass > 0.0) lit += soil.colour * grassGlow(vRelPos) * (0.42 * grass * (1.0 - vRock));

    // ---- Atmospheric haze -----------------------------------------------
    float haze   = 1.0 - exp(-max(0.0, vDepth - uHazeStart) * uHazeDensity);
    vec3  result = mix(lit, horizonColor(uTimeOfDay, vRelPos), clamp(haze, 0.0, 1.0));

    outColor = vec4(result, hideableLight(haze));
}
