#version 460 core
#include "common/frame.glsl"

// First step of the ambient occlusion: how far away the world is, for every two by two pixels.  As 1 / metres, because that changes
// evenly across a flat surface, however it is tilted, and is 0 for the sky.
//
// Of the four the nearest counts.  Something between two levels of detail has the pixels of both in the weave of common/dither.glsl,
// and one pixel of the four always shows the same part of it: it would be all of one level in this frame and all of the other in the next.

out float nearness;

layout(binding = 0) uniform sampler2D uSceneDepth;

void main() {
    ivec2 first = 2 * ivec2(gl_FragCoord.xy), last = textureSize(uSceneDepth, 0) - 1;
    float depth = 1.0;
    for (int i = 0; i < 4; i++) depth = min(depth, texelFetch(uSceneDepth, min(first + ivec2(i & 1, i >> 1), last), 0).r);
    // The projection has no far plane, so depth = 1 - near / distance.
    nearness = (1.0 - depth) * -2.0 / uProjection[3][2];
}
