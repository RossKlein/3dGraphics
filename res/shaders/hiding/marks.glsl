#version 460 core
#include "common/surface.glsl"
// Marks each of many things that shows in the picture.  Their depth is drawn by now, and with it their numbers, so that what is
// left at a pixel is the number of the one in front there.  See writeNumber in common/surface.glsl.
// Defines supplied by HidingShader: GROUP, and SURFACE_READ.

layout(local_size_x = GROUP, local_size_y = GROUP) in;

layout(std430, binding = 1) buffer Marks { uint marks[]; };    // 1 for those that show

layout(binding = 0) uniform sampler2D kinds;

void main() {
    ivec2 pixel = ivec2(gl_GlobalInvocationID.xy);
    if (any(greaterThanEqual(pixel, textureSize(kinds, 0)))) return;
    int number = numberOf(texelFetch(kinds, pixel, 0));
    if (number >= 0 && marks[number] == 0u) marks[number] = 1u;
}