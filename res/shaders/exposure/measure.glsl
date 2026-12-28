#version 460 core
#include "common/frame.glsl"
#include "exposure/tuning.glsl"

// How far the eye is open, on a single pixel: the logarithm to base 2 of how many times brighter it makes the picture.
// It goes by the mean of the logarithms of brightness, without the darkest and the brightest, so that a little sun or
// sky more does not move it.

in  vec2 uv;
out float open;

layout(binding = 0) uniform sampler2D uSmall;     // as shrink.glsl made it
layout(binding = 1) uniform sampler2D uBefore;    // how far the eye was open
layout(location = 0) uniform float uSeconds;      // since then; negative if there is no before

const int   BINS   = 64;
const float STOPS  = 8.0;     // halvings of the brightness that the bins cover, from 1 down

// 0 to 1: how much one looks against the light.  glare is the share of the picture that glares.
float againstSun(float glare) {
    float towards = dot(transpose(mat3(uView)) * vec3(0.0, 0.0, -1.0), uSunDir);
    return smoothstep(cos(radians(SUN_ANGLES.x)), cos(radians(SUN_ANGLES.y)), towards) * smoothstep(GLARE_SHARE.x, GLARE_SHARE.y, glare)
         * smoothstep(0.0, 0.1, uSunDir.y);
}

void main() {
    float bins[BINS];
    for (int i = 0; i < BINS; i++) bins[i] = 0.0;

    ivec2 size  = textureSize(uSmall, 0);
    float total = 0.0;
    for (int y = 0; y < size.y; y += 2) {
        for (int x = 0; x < size.x; x += 2) {
            vec2  at   = vec2(x + 1, y + 1) / vec2(size);
            vec2  off  = at * 2.0 - 1.0;
            float w    = mix(1.0, CORNERS_COUNT, min(0.5 * dot(off, off), 1.0));
            vec4  four = textureGather(uSmall, at);
            vec4  into = clamp((log2(max(four, vec4(1e-4))) / STOPS + 1.0) * float(BINS - 1), 0.0, float(BINS - 1) - 0.001);
            for (int i = 0; i < 4; i++) {
                // Shared between two bins, so that the mean does not go by steps.
                int bin = int(into[i]);
                float over = into[i] - float(bin);
                bins[bin]     += w * (1.0 - over);
                bins[bin + 1] += w * over;
            }
            total += 4.0 * w;
        }
    }

    float from = IGNORE_DARKEST * total, to = (1.0 - IGNORE_BRIGHTEST) * total;
    float sum = 0.0, passed = 0.0, glare = 0.0;
    float glaring = (log2(GLARING) / STOPS + 1.0) * float(BINS - 1);
    for (int i = 0; i < BINS; i++) {
        float next = passed + bins[i];
        sum   += float(i) * max(min(next, to) - max(passed, from), 0.0);
        passed = next;
        if (float(i) >= glaring) glare += bins[i] / total;
    }
    float mean = (sum / (to - from) / float(BINS - 1) - 1.0) * STOPS;

    float day    = dayShare(uSunDir.y);
    float enough = mix(log2(ENOUGH_NIGHT), log2(ENOUGH_DAY), day);
    float most   = mix(log2(MOST_NIGHT), log2(MOST_DAY), day);
    // Never less than as drawn, which is how an open landscape is meant to look.
    float want = clamp((enough - mean) * FOLLOWS, 0.0, most) * (1.0 - SUN_CLOSES * againstSun(glare));

    open = want;
    if (uSeconds < 0.0) return;
    float was = texelFetch(uBefore, ivec2(0), 0).r;
    // By time and not by frames, so that it is as fast at any frame rate.
    open = mix(want, was, exp(-uSeconds / (want > was ? OPENING : CLOSING)));
}