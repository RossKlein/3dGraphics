#version 460 core
#include "common/frame.glsl"

// The stars as they are, from NASA's picture of the whole sky, see StarMap.  They are so far off that they only move as the camera turns.

in  vec2 uv;
out vec4 fragColor;

uniform vec3  uPole, uMiddle, uEast;     // how it is turned, see Globe
uniform float uZoom;

layout(binding = 0) uniform sampler2D uMap;

#include "space/ray.glsl"
#include "space/allround.glsl"

const float BRIGHT = 1.0;     // to tune: all of them
const float FINER  = 0.6;     // to tune: less is sharper, until small stars flicker

void main() {
    vec3 ray  = rayAt(uv, uZoom);
    // It is seen from inside, so east is to the left on it.
    vec2 at   = vec2(0.5 - atan(dot(ray, uEast), dot(ray, uMiddle)) / 6.2831853, acos(clamp(dot(ray, uPole), -1.0, 1.0)) / 3.1415927);
    fragColor = vec4(encoded(allRound(uMap, at, FINER) * BRIGHT), 1.0);
}