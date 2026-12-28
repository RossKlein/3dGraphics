#version 460 core
// Lists the numbers of the things that marks.glsl has found, each in the first of its two buckets.

layout(local_size_x = 64) in;

// As in test.glsl
struct Thing {
    vec3  middle;
    vec3  reach;
    uvec2 bucket;
    uvec2 start;
};
layout(std430, binding = 0) readonly buffer Things { Thing things[]; };
layout(std430, binding = 1) writeonly buffer Shown { uint shown[]; };
layout(std430, binding = 2) buffer Buckets { uint buckets[]; };         // how many of each are in the list
layout(std430, binding = 3) readonly buffer Marks { uint marks[]; };

layout(location = 0) uniform int count;

void main() {
    uint i = gl_GlobalInvocationID.x;
    if (i >= uint(count) || marks[i] == 0u) return;
    shown[things[i].start.x + atomicAdd(buckets[things[i].bucket.x], 1u)] = i;
}