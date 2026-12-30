#version 460 core
#include "common/frame.glsl"
#include "common/light.glsl"

// Last step of the ambient occlusion: darkens the picture by it, in place.  Of the coarse pixels around, those of the same surface count.
// The alpha of the picture says how much of a pixel's light things close by can keep off, see hideableLight in common/light.glsl.

out vec4 outColor;

layout(binding = 0) uniform sampler2D uOpen;          // of gather.glsl
layout(binding = 1) uniform sampler2D uNearness;      // of shrink.glsl
layout(binding = 2) uniform sampler2D uSceneDepth;
layout(binding = 3) uniform sampler2D uScene;         // drawn to as well, so nothing but the own pixel may be read

// ---- Tuning ---------------------------------------------------------------
const float STRENGTH = 1.0;     // 1 is as it is in life; more makes the gaps darker
const float DARKEST  = 0.30;    // of the light from around, what is left everywhere
const float SAME     = 0.03;    // share of the distance by which a point may lie off a surface and still belong to it
// ---------------------------------------------------------------------------

float nearnessAt(ivec2 pixel, ivec2 last) {
    return (1.0 - texelFetch(uSceneDepth, clamp(pixel, ivec2(0), last), 0).r) * -2.0 / uProjection[3][2];
}

float flatter(float a, float b) { return abs(a) < abs(b) ? a : b; }

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy), last = textureSize(uSceneDepth, 0) - 1;
    float own   = nearnessAt(pixel, last);
    if (own <= 0.0) discard;    // the sky
    vec4 scene = texelFetch(uScene, pixel, 0);
    if (scene.a <= 0.004) discard;

    vec2 tilt = vec2(flatter(nearnessAt(pixel + ivec2(1, 0), last) - own, own - nearnessAt(pixel - ivec2(1, 0), last)),
                     flatter(nearnessAt(pixel + ivec2(0, 1), last) - own, own - nearnessAt(pixel - ivec2(0, 1), last)));
    // Four by four coarse pixels, among which every turn of gather.glsl is once.
    ivec2 first = pixel / 2 - 1;
    vec2  size  = vec2(textureSize(uOpen, 0));
    float sum   = 0.0, total = 0.0;
    for (int j = 0; j < 4; j += 2) {
        for (int i = 0; i < 4; i += 2) {
            ivec2 low      = first + ivec2(i, j);
            vec2  at       = vec2(low + 1) / size;
            vec4  open     = textureGather(uOpen, at), nearness = textureGather(uNearness, at);
            vec2  off      = vec2(2 * low - pixel);    // of the lower left one, in pixels
            vec4  expected = own + tilt.x * (off.x + vec4(0.0, 2.0, 2.0, 0.0)) + tilt.y * (off.y + vec4(2.0, 2.0, 0.0, 0.0));
            // Hardly anything but never nothing, for what is too thin to be among them.
            vec4  counts   = max(1.0 - abs(nearness - expected) / (own * SAME), 0.0) + 1e-3;
            sum   += dot(open, counts);
            total += dot(counts, vec4(1.0));
        }
    }
    float around = mix(DARKEST, 1.0, pow(sum / total, STRENGTH));
    // Colours are encoded, and what is taken off is light.
    outColor = vec4(scene.rgb * pow(1.0 - (1.0 - around) * scene.a, LIGHT_ENCODE), scene.a);
}
