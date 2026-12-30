#version 460 core
#include "common/dither.glsl"
#include "common/shadow.glsl"
#include "common/ground.glsl"
#include "mist/at.glsl"
#include "shafts/way.glsl"

// Shafts of light: how much sunlight the air sends to the camera on the way to what a pixel shows, for a quarter of the pixels.  Where trees
// or hills keep the sun from the air there is none, and that is what makes the shafts.  Air sends most on ahead, so they are brightest
// towards the sun.  Defines supplied by ShaftShader: GROUP, and those of MistShader.

layout(local_size_x = GROUP, local_size_y = GROUP) in;

layout(rg16f, binding = 0) uniform writeonly image2D outShafts;    // x: how much light for each metre of air on the way; y: those metres, see way.glsl
layout(binding = 5) uniform sampler2D uSceneDepth;

// ---- Tuning ---------------------------------------------------------------
const float STRENGTH = 0.90;      // times all of it: the simplest one to change
const float THIN     = 0.0030;    // share of the light that a metre of clear air by the ground sends on
const float MISTY    = 0.0040;    // and that mist does beside, where it is thickest
const float DEEP     = 35.0;      // metres up at which there is about a third of that left, so that there is next to none over the trees
const float AHEAD    = 0.70;      // 0: air sends light on alike to all sides, towards 1: ever more straight on
const int   STEPS    = 16;
// ---------------------------------------------------------------------------

void main() {
    ivec2 cell = ivec2(gl_GlobalInvocationID.xy);
    if (any(greaterThanEqual(cell, imageSize(outShafts)))) return;
    ivec2 size  = textureSize(uSceneDepth, 0), pixel = min(2 * cell, size - 1);
    vec2  ndc   = 2.0 * (vec2(pixel) + 0.5) / vec2(size) - 1.0;
    // The frame may have been drawn shifted by a part of a pixel, see TemporalBlend.
    vec3  seen  = vec3((ndc + uProjection[2].xy) / vec2(uProjection[0][0], uProjection[1][1]), -1.0);
    float along = length(seen);
    vec3  ray   = transpose(mat3(uView)) * seen / along;
    // The projection has no far plane, so depth = 1 - near / distance, and the sky is endlessly far.
    float nearness = (1.0 - texelFetch(uSceneDepth, pixel, 0).r) * -2.0 / uProjection[3][2];
    float away  = along / max(nearness, 1e-6), to = min(away, ENDS.y), light = 0.0;
    float sun   = uShadowPieces.y * smoothstep(0.0, 0.10, uSunDir.y);

    if (sun > 0.0) {
        // Short steps at first and longer ones further out.  Each pixel begins a little further on, and even.glsl blends them.
        const float BEND = 1.7;
        float start = ditherThreshold(vec2(cell));
        for (int i = 0; i < STEPS; i++) {
            float part = (float(i) + start) / float(STEPS), at = to * pow(part, BEND);
            vec3  rel  = ray * at;
            vec2  mist = mistOver(rel);
            float air  = (THIN + MISTY * mist.y) * exp(-max(rel.y + uCameraPos.y - mist.x, 0.0) / DEEP)
                       * smoothstep(BEGINS.x, BEGINS.y, at) * (1.0 - smoothstep(ENDS.x, ENDS.y, at)) * BEND * pow(part, BEND - 1.0);
            // most of the way is over the trees or behind hills, and looking costs more than this
            if (air > 1e-6) light += air * airShadow(rel) * cloudLight(rel);
        }
        // By Henyey and Greenstein, 1 if it were alike to all sides
        float turn = 1.0 + AHEAD * AHEAD - 2.0 * AHEAD * dot(ray, uSunDir);
        light *= to / float(STEPS) * sun * STRENGTH * (1.0 - AHEAD * AHEAD) / (turn * sqrt(turn));
    }
    float air = airTo(to);
    imageStore(outShafts, cell, vec4(light / max(air, 0.05), air, 0.0, 0.0));
}