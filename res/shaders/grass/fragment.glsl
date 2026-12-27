#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "grass/glow.glsl"

in vec3  vRelPos;
in vec3  vNormal;
in vec3  vColour;
in float vAcross;
in float vOpen;
in float vLit;
in float vThin;

const float FOLD    = 0.09;                      // how much lighter one half of a blade is than the other

out vec4 outColor;

void main() {
    vec3 n = normalize(vNormal);
    sunReach = vLit;
    // folded along its middle
    vec3 colour = vColour * (1.0 + FOLD * smoothstep(-0.25, 0.25, vAcross) - 0.5 * FOLD);
#ifdef VIEWED
    outColor = vec4(colour * vOpen, 1.0);    // the light comes when the picture is seen
    return;
#endif
    vec3 lit    = sunAndSky(n, 1.0) * colour * vOpen;

    lit += colour * grassGlow(vRelPos) * (vOpen * vThin);

    float haze = 1.0 - exp(-max(0.0, length(vRelPos) - uHazeStart) * uHazeDensity);
    outColor = vec4(mix(lit, horizonColor(uTimeOfDay, vRelPos), clamp(haze, 0.0, 1.0)), hideableLight(haze));
}