#version 460 core
#include "common/frame.glsl"
#include "common/cloudshade.glsl"
#include "clouds/field.glsl"

// How much sun gets through the low clouds: for every place in the air at their underside, along the way from there to the
// sun.  The map stands still in the air, which drifts, so it has to be drawn again only bit by bit.  Its texels are used over and over: each stands for the nearest
// of the places that are CLOUD_PERIOD apart, so that what comes near on one side replaces what is left behind on the other.

layout(local_size_x = 8, local_size_y = 8) in;
layout(binding = 0, r8) writeonly uniform image2D shades;
layout(location = 0) uniform int firstRow;

const int STEPS = 22;

void main() {
    ivec2 pixel = ivec2(gl_GlobalInvocationID.xy) + ivec2(0, firstRow);
    vec3  to    = cloudSunward();
    vec2  mid   = uCameraPos.xz - uDrift + to.xz * ((CLOUD_BASE - uCameraPos.y) / to.y), place = (vec2(pixel) + 0.5) / vec2(imageSize(shades)) * CLOUD_PERIOD;
    vec3  at    = vec3(place + CLOUD_PERIOD * round((mid - place) / CLOUD_PERIOD), 0.0).xzy;
    vec4  land  = landsAt(at.xz);
    float step_ = highest() / to.y / float(STEPS), depth = 0.0;
    for (int i = 0; i < STEPS; i++) {
        float up, inside = insideCloud(at + to * (step_ * (float(i) + 0.5)), land, 1.0, up);
        depth += clamp((inside - 0.5 * ERODED) * SOLID, 0.0, 1.0);
    }
    imageStore(shades, pixel, vec4(exp(-depth * step_ * EXTINCTION)));
}
