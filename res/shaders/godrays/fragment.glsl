#version 460 core
#include "common/frame.glsl"
#include "common/cloudshade.glsl"

// Second step of the sun's rays, with a quarter of the picture's pixels: gathers the light of light.glsl on the way from each
// pixel to the sun.

in  vec2 uv;
out vec4 fragColor;

layout(binding = 0) uniform sampler2D uLight;

// ---- Tuning ---------------------------------------------------------------
// Steps on the way.  Sixteen pixels that belong together each start a little further on, so they count for 16 times as many.
const int   STEPS    = 64;
// Share of the way to the sun that is gone.
const float DENSITY  = 0.95;
// Brightness of a way that is bright all along, before it fades.
const float WEIGHT   = 2.4;
// How fast the light fades along the way; 0 is not at all.
const float FADES    = 4.04;
// Brightness that the rays near but never reach: 0.2 is subtle, 0.6 dramatic.
const float MAX_RAYS = 0.35;
// Times all of it.  The simplest one to change.
const float EXPOSURE = 1.2;
// ---------------------------------------------------------------------------

const float STARTS[16] = float[16](0.0, 8.0, 2.0, 10.0,  12.0, 4.0, 14.0, 6.0,  3.0, 11.0, 1.0, 9.0,  15.0, 7.0, 13.0, 5.0);

void main() {
    fragColor = vec4(0.0);
    // Most in the hours when the sun is low.  Under a high sun they would only smear its disc.
    float strength = smoothstep(0.0, 0.15, uSunIntensity) * mix(0.75, 0.2, smoothstep(0.4, 0.75, uSunIntensity));
    if (strength <= 0.0) return;
    strength *= mix(0.15, 1.0, cloudLight(vec3(0.0)));    // hardly any with the sun behind a cloud

    ivec2 own   = ivec2(gl_FragCoord.xy) & 3;
    float start = (STARTS[own.y * 4 + own.x] + 0.5) / 16.0;
    vec2  pace  = (uSunScreen - uv) * (DENSITY / float(STEPS));
    vec2  at    = uv + start * pace;
    float left  = exp(-FADES * start / float(STEPS)), each = exp(-FADES / float(STEPS));
    float light = 0.0;
    for (int i = 0; i < STEPS; i++) {
        light += left * textureLod(uLight, at, 0.0).r;
        at    += pace;
        left  *= each;
    }
    vec3 rays = light * (WEIGHT / float(STEPS)) * uSunColor;
    fragColor = vec4(MAX_RAYS * (1.0 - exp(-rays / MAX_RAYS)) * EXPOSURE * strength, 1.0);
}
