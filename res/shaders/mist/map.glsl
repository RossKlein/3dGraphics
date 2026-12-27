#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"

// How much mist lies where, and how high the ground is there on the whole: for every point of one ring of the ground, that is
// every 16 m up to 2 km from the camera.  Defines supplied by MistShader: RING_VERTS, LOD_COUNT, RING, GROUND_KINDS.

layout(local_size_x = 8, local_size_y = 8) in;

layout(binding = 0, rg32f) writeonly uniform image2D outMist;    // x: metres above the sea, y: how thick the mist is
layout(location = 0) uniform float misty[GROUND_KINDS];          // by the kind of ground, see GroundType.misty

const float PATCHES = 85.0;                 // metres across the thicker and the thinner patches
const vec2  UNEVEN  = vec2(0.45, 1.55);     // how thick it is in those, on the whole 1
const float DRIFTS  = 0.12;                 // how fast they go, against the clouds

float random(ivec2 c) {
    uint v = uint(c.x) * 747796405u + uint(c.y) * 2891336453u + 277803737u;
    v = (v ^ (v >> 15u)) * 2246822519u;
    v = (v ^ (v >> 13u)) * 3266489917u;
    return float((v ^ (v >> 16u)) >> 8u) / 16777216.0;
}

float noise(vec2 p) {
    ivec2 i = ivec2(floor(p));
    vec2  f = p - vec2(i);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(random(i), random(i + ivec2(1, 0)), f.x), mix(random(i + ivec2(0, 1)), random(i + ivec2(1, 1)), f.x), f.y);
}

void main() {
    ivec2 cell = ivec2(gl_GlobalInvocationID.xy);
    // Smoothed, so that mist fades out over the border of a forest and lies level over small hollows, which it fills.
    float height = 0.0, mist = 0.0, total = 0.0;
    for (int j = -2; j <= 2; j++) {
        for (int i = -2; i <= 2; i++) {
            ivec3 texel = ringTexel(RING, cell + ivec2(i, j));
            float share = exp(-0.25 * float(i * i + j * j));
            height += share * texelFetch(groundHeight, texel, 0).r;
            mist   += share * misty[int(texelFetch(groundColour, texel, 0).r * 255.0 + 0.5)];
            total  += share;
        }
    }
    vec2  world = vec2(uRingOrigins[RING].xy + cell) * uRings[RING].z - DRIFTS * uDrift;
    float thick = 0.7 * noise(world / PATCHES) + 0.3 * noise(world / (0.4 * PATCHES));
    imageStore(outMist, cell, vec4(height / total, mist / total * mix(UNEVEN.x, UNEVEN.y, smoothstep(0.2, 0.8, thick)), 0.0, 0.0));
}
