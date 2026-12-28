#version 460 core
#include "common/frame.glsl"

// Second step of the ambient occlusion, known as GTAO (Jimenez and others, "Practical Realtime Strategies for Accurate Indirect
// Occlusion", 2016): how much of the sky each point sees past what stands close by.  Through the point go a few cuts along the line of
// sight.  In each, steps to both sides find how high the horizon is there, and how much light comes in between the two is known exactly.

out float open;    // 1 where nothing is in the way, 0 where nothing comes in

layout(binding = 0) uniform sampler2D uNearness;      // of shrink.glsl
layout(binding = 1) uniform sampler2D uSceneDepth;    // of the whole picture

// ---- Tuning ---------------------------------------------------------------
const float REACH       = 3.0;      // metres up to which things darken each other
const float REACH_LEAST = 0.018;    // and at least this share of the picture's height, so that from high up whole crowns and rocks do
const float REACH_MOST  = 0.25;     // and at most this share, close up
const float THIN        = 0.7;      // how much less those darken that are far before or behind: blades and leaves are not walls
const vec2  ENDS        = vec2(900.0, 1500.0);    // metres from the camera over which it is given up
const int   CUTS        = 2;
const int   STEPS       = 4;        // to each side in each cut
// ---------------------------------------------------------------------------

const float PI = 3.14159265;
// Four by four pixels each turn their cuts and shift their steps in another way, and around.glsl takes the mean of them.
const float TURNS[16]  = float[16](0.0, 8.0, 2.0, 10.0,  12.0, 4.0, 14.0, 6.0,  3.0, 11.0, 1.0, 9.0,  15.0, 7.0, 13.0, 5.0);
const float SHIFTS[16] = float[16](5.0, 0.0, 11.0, 14.0,  10.0, 15.0, 4.0, 1.0,  6.0, 3.0, 8.0, 13.0,  9.0, 12.0, 7.0, 2.0);

// A place in the picture, 0 to 1, as seen by the camera, which looks along -z.
vec3 seenAt(vec2 at, float nearness) {
    vec2 ndc = 2.0 * at - 1.0;
    // The frame may have been drawn shifted by a part of a pixel, see TemporalBlend.
    return vec3((ndc + uProjection[2].xy) / vec2(uProjection[0][0], uProjection[1][1]), -1.0) / max(nearness, 1e-6);
}

// The same of a coarse pixel, which is two by two of the picture's; size is that of the picture.
vec3 seenAtCoarse(ivec2 pixel, ivec2 size) {
    pixel = clamp(pixel, ivec2(0), textureSize(uNearness, 0) - 1);
    return seenAt((2.0 * vec2(pixel) + 1.0) / vec2(size), texelFetch(uNearness, pixel, 0).r);
}

// Of two differences to neighbours the one that stays on the same surface.  At the picture's rim one of them is nothing.
vec3 flatter(vec3 a, vec3 b) { return b == vec3(0.0) || (a != vec3(0.0) && abs(a.z) < abs(b.z)) ? a : b; }

float angleOf(float cosine) { return acos(clamp(cosine, -1.0, 1.0)); }

void main() {
    ivec2 own      = ivec2(gl_FragCoord.xy), size = textureSize(uSceneDepth, 0), coarse = textureSize(uNearness, 0);
    float nearness = texelFetch(uNearness, own, 0).r;
    open = 1.0;
    if (nearness * ENDS.y <= 1.0) return;    // the sky too

    // All of it from the coarse pixels: the picture's own neighbours may be of another level of detail, and make steps of a flat wall.
    vec3  p     = seenAtCoarse(own, size);
    vec3  right = flatter(seenAtCoarse(own + ivec2(1, 0), size) - p, p - seenAtCoarse(own - ivec2(1, 0), size));
    vec3  up    = flatter(seenAtCoarse(own + ivec2(0, 1), size) - p, p - seenAtCoarse(own - ivec2(0, 1), size));
    vec3  n     = cross(right, up);
    if (dot(n, n) <= 0.0) return;
    n = normalize(n);
    vec3  toEye = normalize(-p);

    float tall  = 2.0 * -p.z / uProjection[1][1];    // metres that the picture is high at that distance
    float reach = clamp(REACH, REACH_LEAST * tall, REACH_MOST * tall);
    vec2  wide  = reach / tall * vec2(float(size.y) / float(size.x), 1.0);    // the same as a share of the picture
    float least = 1.4 * tall / (reach * 0.5 * float(size.y));                 // so that no step ends in the pixel it starts from

    int   which = (own.y & 3) * 4 + (own.x & 3);
    float later = float(uDitherTurn) / 64.0;
    float turn  = (TURNS[which] + later) / 16.0, shift = fract((SHIFTS[which] + 0.5) / 16.0 + later);

    float seen = 0.0;
    for (int cut = 0; cut < CUTS; cut++) {
        float angle = PI * (float(cut) + turn) / float(CUTS);
        vec2  along = vec2(cos(angle), sin(angle));
        vec3  side  = vec3(along, 0.0) - dot(vec3(along, 0.0), toEye) * toEye;
        vec3  axis  = normalize(cross(side, toEye));
        vec3  inCut = n - axis * dot(n, axis);
        float share = length(inCut);
        if (share < 1e-4) continue;
        float upright = clamp(dot(inCut, toEye) / share, 0.0, 1.0);
        float leans   = sign(dot(side, inCut)) * acos(upright);

        // The cosines of the horizons to both sides, which begin at the surface itself.
        vec2 surface = vec2(cos(leans + 0.5 * PI), cos(leans - 0.5 * PI)), horizon = surface;
        for (int i = 0; i < STEPS; i++) {
            float far = (float(i) + shift) / float(STEPS);
            vec2  off = along * wide * (far * far + least);
            for (int way = 0; way < 2; way++) {
                vec2  at     = gl_FragCoord.xy / vec2(coarse) + (way == 0 ? off : -off);
                if (any(lessThan(at, vec2(0.0))) || any(greaterThanEqual(at, vec2(1.0)))) continue;
                ivec2 there  = ivec2(at * vec2(coarse));
                vec3  to     = seenAtCoarse(there, size) - p;
                float counts = 1.0 - smoothstep(0.3, 1.0, length(vec3(to.xy, to.z * (1.0 + THIN))) / reach);
                horizon[way] = max(horizon[way], mix(surface[way], dot(to, toEye) / max(length(to), 1e-5), counts));
            }
        }
        float h0 = -angleOf(horizon.y), h1 = angleOf(horizon.x);
        seen += share * 0.25 * (2.0 * upright + 2.0 * (h0 + h1) * sin(leans) - cos(2.0 * h0 - leans) - cos(2.0 * h1 - leans));
    }
    open = mix(clamp(seen / float(CUTS), 0.0, 1.0), 1.0, smoothstep(ENDS.x, ENDS.y, 1.0 / nearness));
}
