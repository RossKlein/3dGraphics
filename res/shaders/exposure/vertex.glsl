#version 460 core
#include "common/frame.glsl"
#include "exposure/tuning.glsl"

in vec2 aPos;

out vec2 uv;
flat out float vTimes;       // how many times brighter
flat out float vContrast;    // exponent of the contrast, less 1
flat out float vPivot;       // brightness that it leaves alone
flat out float vWhite;       // what white has become by both
flat out float vToneContrast;    // of the tonemapping

layout(binding = 1) uniform sampler2D uOpen;    // as measure.glsl made it

void main() {
    uv          = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.0, 1.0);

    float open = texelFetch(uOpen, ivec2(0), 0).r;
    vTimes     = exp2(open);
    vContrast  = CONTRAST * open;
    vPivot     = mix(PIVOT_NIGHT, PIVOT_DAY, dayShare(uSunDir.y));
    vWhite     = vTimes * pow(vTimes / vPivot, vContrast);
    vToneContrast = mix(TONE_CONTRAST_NIGHT, TONE_CONTRAST_DAY, smoothstep(-0.30, -0.02, uSunDir.y));    // dusk is as rich as day
}