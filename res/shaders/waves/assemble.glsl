#version 460 core

// Makes of the sums what common/waves.glsl reads, and remembers for a while where the crests were squeezed, for the foam.

layout(local_size_x = 8, local_size_y = 8) in;

layout(binding = 0, rgba32f) readonly  uniform image2DArray one;
layout(binding = 1, rgba32f) readonly  uniform image2DArray two;
layout(binding = 2, rgba16f) writeonly uniform image2DArray shifts;
layout(binding = 3, rgba16f)           uniform image2DArray slopes;

layout(location = 0) uniform float step_;    // seconds since the last time

const float SHARP = 1.15;                          // how far waves are squeezed sideways into crests
const vec4  LASTS = vec4(5.0, 4.0, 2.4, 1.2);      // seconds until about a third is left of what was squeezed, for each size of tile

void main() {
    ivec3 at = ivec3(gl_GlobalInvocationID);
    vec4  a  = imageLoad(one, at), b = imageLoad(two, at);
    float xx = 1.0 + SHARP * b.z, zz = 1.0 + SHARP * b.w, xz = SHARP * a.w;
    vec2  slope = b.xy / max(vec2(xx, zz), 0.4);
    float squeezed = 1.0 - (xx * zz - xz * xz);    // 1 where the water would fold over
    float before   = imageLoad(slopes, at).a * exp(-step_ / LASTS[at.z]);

    imageStore(shifts, at, vec4(SHARP * a.x, a.y, SHARP * a.z, 0.0));
    imageStore(slopes, at, vec4(slope, dot(slope, slope), max(squeezed, before)));
}