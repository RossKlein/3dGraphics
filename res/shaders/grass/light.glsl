#version 460 core
#include "common/frame.glsl"
#include "common/shadow.glsl"
#include "grass/kinds.glsl"

// How much sun each clump gets that placing.glsl has placed, once the shadows are drawn.  Defines supplied by GrassPlaceShader: BINS.

layout(local_size_x = 64) in;

layout(std430, binding = 0) buffer Clumps { Clump clumps[]; };
struct Command { uint count, instances, firstIndex; int baseVertex; uint firstInstance; };
layout(std430, binding = 1) readonly buffer Commands { Command commands[BINS + 1]; };

layout(location = 200) uniform int bin;

void main() {
    if (gl_GlobalInvocationID.x >= commands[bin].instances) return;
    uint  i     = commands[bin].firstInstance + gl_GlobalInvocationID.x, look = clumps[i].look;
    int   kind  = int(look & 15u);
    vec3  slope = vec3(vec2(look >> 12 & 255u, look >> 20 & 255u) / 127.5 - 1.0, 0.0).xzy;
    slope.y     = sqrt(max(1.0 - dot(slope.xz, slope.xz), 0.04));
    float lit   = sunShadow(sunlitAt(clumps[i].foot, kind, unpackUnorm2x16(clumps[i].sized).x), slope) * float(look >> 4 & 255u);
    clumps[i].look = look & ~(255u << 4) | uint(round(lit)) << 4;
}