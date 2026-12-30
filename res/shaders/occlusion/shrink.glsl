#version 460 core
#include "common/frame.glsl"

// First step of the ambient occlusion: how far away the world is, for every second pixel across and up.  As 1 / metres, because that
// changes evenly across a flat surface, however it is tilted, and is 0 for the sky.

out float nearness;

layout(binding = 0) uniform sampler2D uSceneDepth;

void main() {
    ivec2 pixel = min(2 * ivec2(gl_FragCoord.xy), textureSize(uSceneDepth, 0) - 1);
    // The projection has no far plane, so depth = 1 - near / distance.
    nearness = (1.0 - texelFetch(uSceneDepth, pixel, 0).r) * -2.0 / uProjection[3][2];
}
