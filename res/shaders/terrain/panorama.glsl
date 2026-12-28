#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"
#include "common/surface.glsl"

// The ground as water mirrors it, in the mean colours of the soils.
in vec3 vRelPos;
in vec3 vNormal;
in vec2 vCell;
flat in int vRing;

#include "panorama/write.glsl"

void main() {
    float loose;
    vec3  colour = meanColour(ringTexel(vRing, ivec2(vCell + 0.5)), loose).rgb;
    vec3  n      = normalize(vNormal);
    writeSurface(Surface(colour, n, n, AS_PLAIN, 0.0, 0.0));
}
