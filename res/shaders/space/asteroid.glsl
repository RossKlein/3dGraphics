#version 460 core
#include "common/frame.glsl"
#include "common/stone.glsl"
#include "common/surface.glsl"

// Bare stone in the light of the sun alone, as nothing in space throws any back.

in vec3 vRelPos;
in vec3 vStonePos;
in vec3 vStoneNormal;
flat in mat3 vTurn;
flat in float vDark;
flat in uint vSeed;

layout(location = 9) uniform vec3 uSun;       // from the camera, metres
layout(location = 8) uniform ivec4 uStone;      // the layers of its textures, as uStones of common/stone.glsl has them

const vec3  PALE   = vec3(0.60, 0.52, 0.44);    // the two that a rock's colour lies between, gamma-encoded as all colours are
const vec3  DARK   = vec3(0.36, 0.33, 0.31);
const float BRIGHT = 1.1;       // of the sun on it, where 1 shows a colour as it is
const float NIGHT  = 0.035;     // of that, what is left on the side away from the sun, less where it is seen at a slant, so that it has a shape

void main() {
    vec3 n     = normalize(vStoneNormal);
    vec4 face  = stoneSurface(uStone, vSeed, true, vStonePos, vStonePos, n, dFdx(vStonePos), dFdy(vStonePos), length(vRelPos) / LARGER);
    vec3 sunward = normalize(uSun - vRelPos);
    vec3 bumpy = normalize(vTurn * normalize(n - face.xyz + dot(face.xyz, n) * n));
    vec3 smooth_ = normalize(vTurn * n);

    // Where the rock itself is turned away from the sun, no bump of it can be lit.
    float sun    = max(dot(bumpy, sunward), 0.0) * smoothstep(-0.05, 0.15, dot(smooth_, sunward));
    float night  = 0.15 + 0.85 * pow(max(-dot(bumpy, normalize(vRelPos)), 0.0), 1.5);
    vec3  colour = pow(mix(PALE, DARK, vDark) * (1.0 + face.w), vec3(2.2)) * BRIGHT * (NIGHT * night + sun);
    writeFinished(vec4(pow(colour, vec3(1.0 / 2.2)), 0.0));
}