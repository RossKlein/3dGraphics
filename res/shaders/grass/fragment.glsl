#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/cloudshade.glsl"
#include "common/glow.glsl"

in vec3  vRelPos;
in vec3  vNormal;
in vec3  vColour;
in float vAcross;
in float vOpen;
in float vLit;
in float vThin;

const float FOLD    = 0.09;                      // how much lighter one half of a blade is than the other

#include "common/surface.glsl"

void main() {
    vec3 n = normalize(vNormal);
    sunReach = vLit;
    // folded along its middle
    vec3 colour = vColour * (1.0 + FOLD * smoothstep(-0.25, 0.25, vAcross) - 0.5 * FOLD);
#ifdef VIEWED
    writeFinished(vec4(colour * vOpen, 1.0));    // the light comes when the picture is seen
    return;
#endif
    underCloud  = shadeOfClouds(vRelPos);
    lookAround(vRelPos);
    vec3 lit    = sunAndSky(n, 1.0) * colour * vOpen;

    lit += colour * grassGlow(vRelPos) * (vOpen * vThin);

    vec3 haze = hazeOver(length(vRelPos));
    writeBlown(vec4(mix(lit, horizonColor(uTimeOfDay, vRelPos), haze), hideableLight(haze.g)));
}