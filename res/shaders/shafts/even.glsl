#version 460 core
#include "shafts/way.glsl"

// Takes the grain out of what gather.glsl has made.  The sixteen pixels of any four by four there begin their steps at sixteen places spread
// evenly over a step, so that together they look sixteen times as closely.  Across five by five with the sides counting half, each of those
// places counts exactly as much as any other, wherever the middle is.  Defines supplied by ShaftShader: GROUP.

layout(local_size_x = GROUP, local_size_y = GROUP) in;

layout(rg16f, binding = 0) uniform writeonly image2D outShafts;
layout(binding = 17) uniform sampler2D uShafts;

void main() {
    ivec2 cell = ivec2(gl_GlobalInvocationID.xy), last = imageSize(outShafts) - 1;
    if (any(greaterThan(cell, last))) return;
    float air = texelFetch(uShafts, cell, 0).y, sum = 0.0, all = 0.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2  found = texelFetch(uShafts, clamp(cell + ivec2(x, y), ivec2(0), last), 0).xy;
            float w     = (abs(x) == 2 ? 0.5 : 1.0) * (abs(y) == 2 ? 0.5 : 1.0) * tellsOf(air, found.y);
            sum += w * found.x;
            all += w;
        }
    }
    imageStore(outShafts, cell, vec4(sum / all, air, 0.0, 0.0));
}