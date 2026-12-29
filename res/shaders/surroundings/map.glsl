#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"

// What common/surroundings.glsl looks up, for every point of one ring of the ground, that is every 16 m up to 2 km from the camera.
// Defines supplied by SurroundingsShader: RING_VERTS, LOD_COUNT, RING, GROUND_KINDS.

layout(local_size_x = 8, local_size_y = 8) in;

layout(binding = 0, rgba16f) writeonly uniform image2D outMap;
layout(location = 0) uniform float leafy[GROUND_KINDS];    // by the kind of ground, see GroundType.leafy

void main() {
    ivec2 cell = ivec2(gl_GlobalInvocationID.xy);
    // Smoothed, as light comes from all around.
    float height = 0.0, leaves = 0.0, total = 0.0;
    vec3  colour = vec3(0.0);
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            ivec3 texel = ringTexel(RING, cell + ivec2(i, j));
            float share = float((2 - abs(i)) * (2 - abs(j))), loose;
            height += share * texelFetch(groundHeight, texel, 0).r;
            leaves += share * leafy[int(texelFetch(groundColour, texel, 0).r * 255.0 + 0.5)];
            // As light, as common/light.glsl has it.
            colour += share * pow(meanColour(texel, loose).rgb, vec3(1.45));
            total  += share;
        }
    }
    colour /= max(dot(colour, vec3(0.30, 0.59, 0.11)), 1e-4);
    imageStore(outMap, cell, vec4(height / total, leaves / total, colour.r, colour.b));
}
