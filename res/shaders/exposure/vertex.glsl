#version 460 core
#include "common/frame.glsl"
#include "exposure/tuning.glsl"
#include "bloom/tuning.glsl"

in vec2 aPos;

out vec2 uv;
flat out float vTimes;       // how many times brighter
flat out float vContrast;    // exponent of the contrast, less 1
flat out float vPivot;       // brightness that it leaves alone
flat out float vWhite;       // what white has become by both
flat out float vToneContrast;    // of the tonemapping
flat out float vToneDarks;       // the same for the darks
flat out float vToneHighlights;  // how far whites are spread
flat out float vBloom;           // how strong the glow is

layout(binding = 1) uniform sampler2D uOpen;    // as measure.glsl made it

void main() {
    uv          = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.0, 1.0);

    float open = texelFetch(uOpen, ivec2(0), 0).r;
    vTimes     = exp2(open);
    vContrast  = CONTRAST * open;
    vPivot     = mix(PIVOT_NIGHT, PIVOT_DAY, dayShare(uSunDir.y));
    // as opened.glsl does it
    float white = pow(vTimes, 1.0 - HOLDS_BACK);
    vWhite     = white * pow(white / vPivot, vContrast * BRIGHTENS);
    float day     = smoothstep(-0.30, -0.02, uSunDir.y);    // dusk is as rich as day
    vToneContrast = mix(TONE_CONTRAST_NIGHT, TONE_CONTRAST_DAY, day);
    vToneDarks    = mix(TONE_CONTRAST_NIGHT, TONE_CONTRAST_DARKS, day);
    // An open eye makes the brightest parts brighter by itself, and leaves in the sun would wash out.
    vToneHighlights = TONE_HIGHLIGHTS * clamp(2.0 - vTimes, 0.0, 1.0);
    vBloom = BLOOM_STRENGTH * mix(1.0, BLOOM_MIDDAY, smoothstep(BLOOM_HIGH.x, BLOOM_HIGH.y, uSunDir.y));
}