#version 460 core

// A picture of foam that repeats: a web of thin lines round bubbles of many sizes.  Bright is where foam stays longest.

layout(local_size_x = 8, local_size_y = 8) in;
layout(binding = 0, r8) writeonly uniform image2D web;

#include "common/tiles.glsl"

void main() {
    ivec2 texel = ivec2(gl_GlobalInvocationID.xy);
    vec2  at    = (vec2(texel) + 0.5) / vec2(imageSize(web));
    vec2  bent  = at + 0.030 * (vec2(smooth_(at, ivec2(9), 1), smooth_(at, ivec2(9), 2)) - 0.5) + 0.012 * (vec2(smooth_(at, ivec2(27), 3), smooth_(at, ivec2(27), 4)) - 0.5);
    float large = border(bent, ivec2(7), 5), middle = border(bent, ivec2(17), 6), small = border(bent, ivec2(43), 7);
    float lines = max(large * large, max(0.80 * middle * middle, 0.55 * small * small));
    float value = 0.62 * lines + 0.38 * (0.6 * smooth_(at, ivec2(6), 8) + 0.4 * smooth_(at, ivec2(19), 9));
    imageStore(web, texel, vec4(clamp(value, 0.0, 1.0)));
}
