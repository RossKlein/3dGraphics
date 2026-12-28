#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/cloudshade.glsl"
#include "clouds/field.glsl"

// Goes along the view ray of every pixel of a small picture, through the layers of cloud, and adds up what light comes
// from there.  Steps begin somewhere else in every frame and every pixel; clouds/blend.glsl makes a smooth picture of it.
// With MIRRORED it draws a part of the picture of common/cloudmirror.glsl instead, which it blends by itself.

layout(local_size_x = 8, local_size_y = 8) in;
layout(binding = 0, rgba16f) writeonly uniform image2D outLight;    // light, and the share of what is behind that is seen through
layout(location = 0) uniform int frame;
#ifdef MIRRORED
#include "common/cloudmirror.glsl"
layout(location = 1) uniform int   part;      // of PARTS, which rows of work groups are drawn
layout(location = 2) uniform vec2  origin;    // metres in the air along x and z of the place that it is seen from
layout(location = 3) uniform vec2  moved;     // metres from the place that the last picture was seen from to there
layout(location = 4) uniform float share;     // of the new picture; the rest is of the last
#else
layout(binding = 1, r32f)    writeonly uniform image2D outAway;     // metres to about where the cloud is, 0 for none
layout(binding = 3) uniform sampler2D sceneDepth;
#endif

const float REACH      = 45000.0;    // metres to which low clouds are drawn
const float FADE       = 22000.0;    // over which they fade into the sky
const float HIGH_FADE  = 60000.0;    // the same of the high ones
#ifdef MIRRORED
const float FINE_STEP  = 60.0;       // metres that steps are at best
const int   LEAST      = 12, MOST = 40;
#else
const float FINE_STEP  = 22.0;
const int   LEAST      = 16, MOST = 96;
#endif
const float ENOUGH     = 0.01;       // share seen through under which nothing further counts

// ---- Light ----------------------------------------------------------
const vec3  SUN_HIGH   = vec3(1.0, 0.97, 0.91);
const vec3  SUN_LOW    = vec3(1.0, 0.56, 0.27);
const float SUN        = 2.05;
const vec3  SKY_DAY    = vec3(0.50, 0.60, 0.76);
const vec3  SKY_DUSK   = vec3(0.24, 0.21, 0.29);
const vec3  SKY_NIGHT  = vec3(0.016, 0.018, 0.032);
const float ENCODE     = 1.0 / 1.45;    // as in common/light.glsl
// How far beyond white bright clouds go, as their rims do before the sun, and the brightest there is; in real light.
const float BEYOND_WHITE = 0.55, BRIGHTEST = 9.0;
// Metres from a point towards the sun that are looked at, for how deep in the cloud it is.
const float SUNWARD[6] = float[](0.0, 25.0, 70.0, 160.0, 340.0, 760.0);

// Light goes on mostly the way it came; 1 on average.
float phase(float cosine, float g) { return (1.0 - g * g) / pow(1.0 + g * g - 2.0 * g * cosine, 1.5); }

vec3  seenFrom;    // in the world
vec3  sunColour, skyColour;
float cosine;

// Of the sun, what comes to a point from which it lies so deep.  Three terms: what comes straight, and twice what has been
// thrown about before, which gets further and goes all ways.
float sunThrough(float depth) {
    float sum = 0.0, share = 1.0, thick = 1.0, g = 1.0;
    for (int i = 0; i < 3; i++) {
        sum += share * exp(-depth * thick) * mix(phase(cosine, 0.76 * g), phase(cosine, -0.25 * g), 0.55);
        share *= 0.52; thick *= 0.28; g *= 0.5;
    }
    return sum;
}

float random(ivec2 pixel) {
    // moved on by frames, so that over time every pixel gets all of them
    return fract(52.9829189 * fract(dot(vec2(pixel) + 5.588238 * float(frame), vec2(0.06711056, 0.00583715))));
}

// What is seen so far along a ray, nearest first.
struct Seen { vec3 light; float through, away, all; };

void lay(inout Seen seen, vec3 light, float covers, float dist) {
    float share = seen.through * covers;
    seen.light   += share * light;
    seen.away    += share * dist;
    seen.all     += share;
    seen.through -= share;
}

// Where a ray is between two heights above its start; nothing if the second is not above the first.
vec2 between(float upwards, float low, float high) {
    if (abs(upwards) < 1e-5) upwards = 1e-5;
    vec2 t = vec2(low, high) / upwards;
    return vec2(max(min(t.x, t.y), 0.0), max(t.x, t.y));
}

// ---- Low clouds -----------------------------------------------------

void low(inout Seen seen, vec3 ray, float start) {
    if (uClouds.x < 0.01) return;
    vec2 t = between(ray.y, CLOUD_BASE - seenFrom.y, CLOUD_BASE + highest() - seenFrom.y);
    t.y = min(t.y, REACH);
    if (t.x >= t.y) return;

    vec3 eye = seenFrom - vec3(uDrift.x, CLOUD_BASE, uDrift.y);
    int  steps = clamp(int((t.y - t.x) / FINE_STEP), LEAST, MOST);
    // Longer ones the further away.
    float ratio = pow((t.y + 400.0) / (t.x + 400.0), 1.0 / float(steps));
    float at0   = t.x + 400.0;
    float through = 1.0;
    float underside = mix(1.0, 0.42, max(smoothstep(0.35, 0.90, uClouds.x), 0.6 * uClouds.y));
    for (int i = 0; i < steps; i++) {
        float step_ = at0 * (ratio - 1.0), dist = at0 + step_ * start - 400.0;
        at0 *= ratio;
        vec3  at  = eye + ray * dist;
        float lod = clamp(log2(step_ / SHAPE_TEXEL) - 1.0, 0.0, 3.0);
        vec4  land = landsAt(at.xz);
        float up, inside = insideCloud(at, land, lod, up);
        if (inside <= 0.0) continue;
        float thick = thickness(at, inside, up, dist, clamp(log2(dist / 1500.0), 0.0, 4.0));
        if (thick <= 0.0) continue;

        float depth = 0.0, other = fract(7.31 * start + 0.61803399 * float(i));
        for (int j = 1; j < SUNWARD.length(); j++) {
            float unused, there = insideCloud(at + uSunDir * mix(SUNWARD[j - 1], SUNWARD[j], other), land, lod + 0.5, unused);
            depth += clamp((there - 0.4 * ERODED) * 0.45 * SOLID, 0.0, 1.0) * (SUNWARD[j] - SUNWARD[j - 1]);
            if (depth * EXTINCTION > 14.0) break;
        }
        // The sky lights the top more than what lies under it, and the rim more than the core.  Below, only clouds that are
        // high or shut out the sky are grey; others are lit by the bright land and by the sky between them.
        float open  = mix(underside, 1.0, up) * (1.0 - 0.25 * clamp(inside * 3.0, 0.0, 1.0));
        vec3  light = sunColour * sunThrough(depth * EXTINCTION) + skyColour * open;

        float fade  = exp(-pow(dist / FADE, 2.0));
        float taken = 1.0 - exp(-thick * EXTINCTION * step_);
        lay(seen, light, taken * fade, dist);
        through *= 1.0 - taken;
        if (through < ENOUGH) break;
    }
}

// ---- High clouds ----------------------------------------------------
// Thin sheets, too far up for their shape to need three dimensions; but they have a height, so that one can fly through.

const vec2  ALONG        = vec2(0.86, 0.51);    // the wind up there, which stays the same
const float RIPPLES_AT   = 7000.0, RIPPLES_HIGH = 160.0;
const float WISPS_AT     = 9500.0, WISPS_HIGH   = 420.0;

float shapeAt(vec2 at, float slice, float lod) { return textureLod(cloudShape, vec3(at, slice), lod).r; }

// How much of a sort, z or w of the weather, there is over a place: over a share of the lands, and there in patches.
float highOver(vec2 at, float share, int sort) {
    float land = smoothstep(1.0 - share, 1.6 - share, landsAt(at)[sort]);
    return land <= 0.0 ? 0.0 : land * smoothstep(0.38, 0.85, weatherAt(0.45 * at + 5000.0)[sort]);
}

// Cirrus: ice that falls and is drawn out into long hair by the wind.
float wisps(vec2 at, float dist) {
    float u = dot(at, ALONG), v = dot(at, vec2(-ALONG.y, ALONG.x)), lod = log2(max(dist / 9000.0, 1.0));
    float grown = highOver(at, uClouds.z, 2);
    if (grown <= 0.0) return 0.0;
    float bend = sin(u / 6100.0 + v / 9300.0) + 0.6 * sin(u / 3700.0 - v / 5100.0 + 1.7) + 0.35 * sin(u / 2300.0 + v / 3100.0);
    v += 900.0 * bend;
    float broad = shapeAt(vec2(u / 23000.0, v / 5200.0), 0.35, 1.0);
    // the tufts from which the hair hangs, and the hair, thinner the finer it is
    float tuft  = shapeAt(vec2(u / 9000.0, v / 4300.0), 0.80, 1.0);
    float hair  = shapeAt(vec2(u / 30000.0, v / 2300.0), 0.55, lod);
    float fine  = textureLod(cloudDetail, vec3(u / 11000.0, v / 760.0, 0.3), lod).r;
    float finest = textureLod(cloudDetail, vec3(u / 5200.0, v / 230.0, 0.7), lod + 1.0).r;
    return grown * smoothstep(0.45, 1.25, 0.55 * broad + 0.40 * hair + 0.35 * tuft) * (0.15 + 1.5 * hair * mix(fine, finest, 0.4));
}

// Rows of small clouds, on the crests of waves in the air.
float ripples(vec2 at, float dist) {
    float u = dot(at, ALONG), v = dot(at, vec2(-ALONG.y, ALONG.x)), lod = log2(max(dist / 6000.0, 1.0));
    float grown = highOver(at, uClouds.w, 3);
    if (grown <= 0.0) return 0.0;
    float stray = shapeAt(vec2(u, v) / 9000.0, 0.45, 2.0);
    float rows  = 0.5 + 0.5 * sin(u / 38.0 + 5.0 * sin(u / 1900.0 + v / 1300.0) + 4.0 * sin(v / 2900.0 - u / 4100.0) + 7.0 * stray);
    // each row falls apart into lumps
    float lumps = textureLod(cloudDetail, vec3(u / 1150.0 + 0.7 * stray, v / 2300.0, 0.6), lod).r;
    float gaps  = shapeAt(vec2(u, v) / 7000.0, 0.25, 0.5);
    rows = mix(0.5, rows, 1.0 / (1.0 + pow(dist / 26000.0, 2.0)));    // finer than a pixel
    return grown * smoothstep(0.55, 1.15, 0.42 * rows + 0.62 * lumps + 0.45 * gaps * grown);
}

void high(inout Seen seen, vec3 ray, float start, bool cirrus) {
    if ((cirrus ? uClouds.z : uClouds.w) < 0.01) return;
    float from = (cirrus ? WISPS_AT : RIPPLES_AT) - seenFrom.y, deep = cirrus ? WISPS_HIGH : RIPPLES_HIGH;
    vec2  t = between(ray.y, from, from + deep);
    if (t.y <= t.x || t.x > 120000.0) return;
    t.y = min(t.y, t.x + 5.0 * deep);
    const int STEPS = 2;
    for (int i = 0; i < STEPS; i++) {
        float dist  = mix(t.x, t.y, (float(i) + start) / float(STEPS));
        vec2  at    = seenFrom.xz + ray.xz * dist - 1.6 * uDrift;
        float thick = cirrus ? wisps(at, dist) : ripples(at, dist);
        float depth = thick * (t.y - t.x) / float(STEPS) * (cirrus ? 0.0011 : 0.0060);
        // the rim of a small cloud lets more light through than its middle
        vec3 light = sunColour * sunThrough(cirrus ? 0.2 : 0.3 + 1.1 * thick) + 0.8 * skyColour;
        lay(seen, light, (1.0 - exp(-depth)) * exp(-pow(dist / HIGH_FADE, 2.0)), dist);
    }
}

// ---- Main -----------------------------------------------------------

// All clouds along a ray: their light, and the share of what is behind that is seen through.
vec4 cloudsAlong(vec3 ray, float start, out float away) {
    away   = 0.0;
    cosine = dot(ray, uSunDir);
    vec3 tod  = skyFactors(uTimeOfDay);
    sunColour = mix(SUN_LOW, SUN_HIGH, smoothstep(0.02, 0.42, uSunDir.y)) * (SUN * smoothstep(-0.12, 0.10, uSunDir.y));
    skyColour = SKY_DAY * tod.x + SKY_DUSK * tod.y + SKY_NIGHT * tod.z;

    Seen seen = Seen(vec3(0.0), 1.0, 0.0, 0.0);
    if (ray.y >= 0.0) { low(seen, ray, start); high(seen, ray, start, false); high(seen, ray, start, true); }
    else              { high(seen, ray, start, true); high(seen, ray, start, false); low(seen, ray, start); }
    if (seen.all <= 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
    away = seen.away / seen.all;
    vec3 much   = seen.light / seen.all;
    vec3 colour = pow(min(1.0 - exp(-much) + BEYOND_WHITE * much * much / (much + 2.0), BRIGHTEST), vec3(ENCODE));
    return vec4(colour * seen.all, 1.0 - seen.all);
}

#ifdef MIRRORED
void main() {
    ivec2 pixel = ivec2(gl_GlobalInvocationID.x, (gl_WorkGroupID.y * PARTS + part) * gl_WorkGroupSize.y + gl_LocalInvocationID.y);
    vec3  ray   = mirrorDirection((vec2(pixel) + 0.5) / vec2(imageSize(outLight)));
    seenFrom    = vec3(origin.x + uDrift.x, 0.0, origin.y + uDrift.y);
    float away;
    vec4  now   = cloudsAlong(ray, random(pixel), away);
    if (share < 1.0) now = mix(textureLod(cloudMirror, mirrorPlace(mirrorTowards(ray, moved, 0.0)), 0.0), now, share);
    imageStore(outLight, pixel, now);
}
#else
void main() {
    ivec2 pixel = ivec2(gl_GlobalInvocationID.xy), size = imageSize(outLight);
    if (any(greaterThanEqual(pixel, size))) return;
    vec2 uv  = (vec2(pixel) + 0.5) / vec2(size), ndc = uv * 2.0 - 1.0;
    vec3 viewRay = normalize(vec3(ndc.x / uProjection[0][0], ndc.y / uProjection[1][1], -1.0));
    vec3 ray     = transpose(mat3(uView)) * viewRay;
    seenFrom     = uCameraPos;

    imageStore(outAway, pixel, vec4(0.0));
    imageStore(outLight, pixel, vec4(0.0, 0.0, 0.0, 1.0));
    // Nothing solid is as high as clouds, so either it hides all of them or none.  By the furthest around, so that there is
    // cloud beside every edge for clouds/show.glsl to take.
    if (uCameraPos.y < CLOUD_BASE) {
        if (ray.y <= 0.001) return;
        vec2  texel = 1.0 / vec2(textureSize(sceneDepth, 0));
        float furthest = 0.0;
        for (int i = 0; i < 4; i++) {
            vec4 four = textureGather(sceneDepth, uv + texel * (vec2(i & 1, i >> 1) * 2.0 - 1.0));
            furthest = max(furthest, max(max(four.x, four.y), max(four.z, four.w)));
        }
        float solid = -0.5 * uProjection[3][2] / max(1.0 - furthest, 1e-9) / -viewRay.z;
        if (solid < (CLOUD_BASE - uCameraPos.y) / ray.y) return;
    }

    float away;
    vec4  clouds = cloudsAlong(ray, random(pixel), away);
    if (clouds.a >= 1.0) return;
    imageStore(outLight, pixel, clouds);
    imageStore(outAway, pixel, vec4(away));
}
#endif
