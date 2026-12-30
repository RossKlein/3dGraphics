#version 460 core
#include "common/atmosphere.glsl"
#include "common/dither.glsl"
#include "common/ground.glsl"

// Lays the mist over the world: how much of it the view passes through on its way to what a pixel shows, by the map of map.glsl.
// It lies on the ground and gets thinner upwards.  Defines supplied by MistShader: RING_VERTS, LOD_COUNT, RING.

in vec2 uv;
layout(location = 0, index = 0) out vec4 light;
layout(location = 0, index = 1) out vec4 through;    // how much of what is behind still shows

layout(binding = 5) uniform sampler2D uSceneDepth;
layout(binding = 16) uniform sampler2D uMist;        // of map.glsl

// ---- Tuning ---------------------------------------------------------------
const float THICK     = 0.0015;               // share of the light lost on a metre where it is thickest: the simplest one to change
const float DEEP      = 16.0;
// metres up at which there is about a third of it left
const vec2  BEGINS    = vec2(12.0, 45.0);     // metres from the camera over which it begins, so that what is close stays clear
const vec2  ENDS      = vec2(1300.0, 1850.0); // and over which it is given up, where the haze of the whole world has begun
const float MOST      = 0.85;                 // of the light, the most that it takes
const float LOW_SUN   = 1.7;                  // times thicker with the sun at the horizon and at night than at noon
const vec3  SHADE     = vec3(0.50, 0.57, 0.54);    // its colour, times that of the sky at the horizon: dimmer, as it lies under trees
const float SUNWARD   = 0.20;                 // how much brighter it is towards the sun
const int   STEPS     = 12;
// ---------------------------------------------------------------------------

const float TOP = 5.0 * DEEP;    // metres over what is seen from which on there is as good as none

float mistAt(vec3 rel) {
    // The points of the map are those of the ring.
    vec2 at    = ((rel.xz - uRings[RING].xy) / uRings[RING].z + float(NV / 2) + 0.5) / float(NV);
    vec2 found = textureLod(uMist, at, 0.0).xy;
    return found.y * exp(-max(rel.y + uCameraPos.y - found.x, 0.0) / DEEP);
}

void main() {
    // The frame may have been drawn shifted by a part of a pixel, see TemporalBlend.
    vec3  seen  = vec3((uv * 2.0 - 1.0 + uProjection[2].xy) / vec2(uProjection[0][0], uProjection[1][1]), -1.0);
    float along = length(seen);
    vec3  ray   = transpose(mat3(uView)) * seen / along;
    // The projection has no far plane, so depth = 1 - near / distance, and the sky is endlessly far.
    float nearness = (1.0 - texelFetch(uSceneDepth, ivec2(gl_FragCoord.xy), 0).r) * -2.0 / uProjection[3][2];
    float to    = min(along / max(nearness, 1e-6), ENDS.y);
    // Seen from high up, only the last stretch leads through it.
    float from  = ray.y < 0.0 ? max(to - TOP / -ray.y, 0.0) : 0.0;

    // Short steps at first and longer ones further out, unless one looks down into it from above.
    float bend = mix(1.8, 1.0, from / to), start = ditherThreshold(gl_FragCoord.xy), sum = 0.0;
    for (int i = 0; i < STEPS; i++) {
        float part = (float(i) + start) / float(STEPS), away = mix(from, to, pow(part, bend));
        sum += mistAt(ray * away) * bend * pow(part, bend - 1.0) * smoothstep(BEGINS.x, BEGINS.y, away) * (1.0 - smoothstep(ENDS.x, ENDS.y, away));
    }
    float hour = mix(LOW_SUN, 1.0, smoothstep(0.0, 0.6, uSunDir.y));
    float mist = MOST * (1.0 - exp(-sum * (to - from) / float(STEPS) * THICK * hour / MOST));
    if (mist < 0.002) discard;

    vec3 colour = paleSky(uTimeOfDay, ray) * SHADE;
    colour += uSunColor * (SUNWARD * pow(max(dot(ray, uSunDir), 0.0), 5.0) * smoothstep(0.0, 0.15, uSunDir.y));
    light   = vec4(colour * mist, 0.0);
    through = vec4(vec3(1.0 - mist), 1.0);
}
