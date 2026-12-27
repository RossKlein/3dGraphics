#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/seawater.glsl"
#include "common/riverwater.glsl"
#include "common/ground.glsl"

// The sea from above: the colour of the water over what is under it, the sky and the sun mirrored in its waves, and foam.

layout(binding = 5) uniform sampler2D uSceneDepth;
#include "common/water.glsl"
#include "common/waves.glsl"
#include "common/breakers.glsl"
#include "common/cloudshade.glsl"

// ---- Tunables -------------------------------------------------------

const float CLOUDY    = 0.60;                     // of the sun, what gets to water under a cloud
const vec3  CLOUD_RGB = vec3(0.66, 0.69, 0.73);   // what a sky full of clouds looks like in it

const float GLITTER     = 0.030;                  // strength of the mirrored sun
const float GLITTER_MOST = 3.0;                   // brightest it gets; 1 is white

const vec3  CREST_COLOR = vec3(0.010, 0.170, 0.150);    // of light that comes through a crest, in linear light
const vec3  CREST_RISE  = vec3(-5.0, 11.0, 5.0);          // metres above the still sea over which it does, and how much steeper sides that face the camera count
const vec2  CREST_TONE  = vec2(0.58, 1.55);             // times the colour of the water in troughs and in crests
const vec3  THIN_COLOR  = vec3(0.020, 0.260, 0.210);    // the same of the thin tops of breakers
const float CREST_ALWAYS = 0.30;                        // how much of it is there with the sun behind one

// How far crests have to be squeezed for it, all sizes together, and where it is thickest.  By this much of the sea has any: 0.1% in a
// light wind, 1% in a middling one, 6% in a fresh one.  And how much sooner it comes where the smallest are lost in wide pixels.
const vec3  FOAM_FROM   = vec3(0.70, 0.98, 0.06);
const vec3  FOAM_COLOR  = vec3(0.90, 0.94, 0.95);       // as it is displayed in full light
const vec2  FOAM_WIDE   = vec2(23.0, 6.1);              // metres across its picture, which lies there twice
const float FOAM_SOFT   = 0.22;
const float FOAM_THICK  = 0.88;                         // how much of the water it hides
const float FOAM_BROAD  = 61.0;                         // and across the one that is seen from high up
const vec2  FOAM_HIGH   = vec2(0.10, 0.45);             // metres to a pixel over which that takes over
const vec2  FOAM_FAR    = vec2(0.90, 3.20);             // and over which it turns into an even white
const float FOAM_EVEN   = 0.60;                         // which is this strong
const vec3  FOAM_UNDER  = vec3(0.050, 0.260, 0.270);    // bubbles under and around it, in linear light

// How much sides have to face the camera, near by and where waves are too far for the grid to hide the sides that face away.
const vec2  FACES    = vec2(0.02, 0.38);
const vec2  WAVE_THICK   = vec2(2.5, 0.35);     // of the waves at the shore: times their height, how much more water one looks through, and how
                                                // much brighter sides are that face the sun
const float EDGE_LEVEL = 0.22;                          // how much it counts at least to look along the water, not down on it
const float EDGE = 0.12;                                // metres of water over which it begins at the shore

// ---- Interface ------------------------------------------------------

in vec3  vRel;
in vec2  vRest;
in vec4  vStrength;
in float vRise;
in vec4  vCoast;
in vec3  vOut;
#ifdef WASH
in float vCovers;
in float vSeaHigher;
in vec3  vFiner;
const float WASH_EDGE   = 0.10;    // metres of the wave's height over which the wash begins
const float WASH_UNEVEN = 0.16;    // and by how much its edge is frayed
#endif

layout(binding = 14) uniform sampler2D foamWeb;
layout(binding = 8) uniform sampler2DArray groundWater;    // of rivers, x: metres above the ground, w: 0 to 1 how much is left of them where they run out into the sea

const float RIVER_WITHIN = 14.0;                    // metres of still water, under which there may be one
const vec3  OVER_RIVER   = vec3(0.12, 0.012, 1.2);  // metres that the sea has to stand higher than a river to hide it, more for each metre inland, and at most
const float MIXES_OVER   = 0.90;                    // metres above that over which it loses the colour of the river

// Added to what is behind, and how much of that still shows.
layout(location = 0, index = 0) out vec4 light;
layout(location = 0, index = 1) out vec4 through;

// ---- Foam -----------------------------------------------------------

// dx and dy: how vRest changes from pixel to pixel
float foamWebAt(vec2 at, float wide, vec2 dx, vec2 dy) { return textureGrad(foamWeb, at / wide, dx / wide, dy / wide).r; }

// How white it is where so much foam has come: the less there is, the fewer of the lines of its web.
float foamAt(float much, float footprint, vec2 dx, vec2 dy) {
    if (much <= 0.003) return 0.0;
    vec2  at   = mod(uCameraPos.xz, FOAM_WIDE.x * FOAM_WIDE.y * 10.0) + vRest;
    float web  = 0.6 * foamWebAt(at, FOAM_WIDE.x, dx, dy) + 0.4 * foamWebAt(vec2(-at.y, at.x), FOAM_WIDE.y, vec2(-dx.y, dx.x), vec2(-dy.y, dy.x));
    float cut  = 0.88 - 0.66 * much;
    float near = smoothstep(cut - FOAM_SOFT * 0.5, cut + FOAM_SOFT * 0.5, web) * min(much * 6.0, 1.0);
    float broad = 0.60 * foamWebAt(at, FOAM_BROAD, dx, dy) + 0.40 * foamWebAt(at, FOAM_WIDE.x, dx, dy);
    float high  = smoothstep(cut - FOAM_SOFT * 0.6, cut + FOAM_SOFT * 0.6, broad) * min(much * 6.0, 1.0);
    near = mix(near, high, smoothstep(FOAM_HIGH.x, FOAM_HIGH.y, footprint));
    return mix(near, FOAM_EVEN * much, smoothstep(FOAM_FAR.x, FOAM_FAR.y, footprint));
}

// ---- Rivers ---------------------------------------------------------

// x: metres above the sea of the river there, y: 0 to 1 how much is left of it, 0 where there is none, z: metres inland.
vec3 riverAt(vec2 rel) {
    Patch p = patchAt(rel);
    if (p.ring < 0) return vec3(0.0);
    ivec3 a = ringTexel(p.ring, p.a), b = ringTexel(p.ring, p.b), c = ringTexel(p.ring, p.c);
    vec4  one = texelFetch(groundWater, a, 0), two = texelFetch(groundWater, b, 0), three = texelFetch(groundWater, c, 0);
    float deep = dot(p.weight, vec3(one.x, two.x, three.x));
    if (deep <= 0.0) return vec3(0.0);
    vec2 ground = p.weight.x * texelFetch(groundHeight, a, 0).rb + p.weight.y * texelFetch(groundHeight, b, 0).rb + p.weight.z * texelFetch(groundHeight, c, 0).rb;
    return vec3(ground.x + deep, min(dot(p.weight, vec3(one.w, two.w, three.w)), 1.0), max(ground.y, 0.0));
}

// ---- Main -----------------------------------------------------------

void main() {
    // Before any discard: beside a pixel that is gone these are garbage, and so is what texture() would make of them.
    vec2 dx = dFdx(vRest), dy = dFdy(vRest);
#ifdef WASH
    // the sea itself stands higher, or a finer ring of the ground is drawn here
    if (vSeaHigher > 0.0 || vFiner.z > 0.0 && all(greaterThan(vFiner.xy, vec2(0.0))) && all(lessThan(vFiner.xy, vec2(RING_VERTS - 1)))) discard;
    float covers = smoothstep(0.0, WASH_EDGE, vCovers + WASH_UNEVEN * (noise(vRest, 1.6, 95u).x - 0.5));
    if (covers <= 0.0) discard;
#endif
    // A river is seen wherever the sea stands no higher than it: also when that draws back between two waves
    float asRiver = 0.0;
    if (vCoast.y < RIVER_WITHIN) {
        vec3 river = riverAt(vRel.xz);
        if (river.y > 0.02) {
            float higher = vRel.y + uCameraPos.y - river.x - OVER_RIVER.x - min(river.z * OVER_RIVER.y, OVER_RIVER.z);
            if (higher < 0.0) discard;
            asRiver = riverShare(river.z, river.x, river.y) * (1.0 - smoothstep(0.0, MIXES_OVER, higher));
        }
    }
    float far    = length(vRel);
    vec3  ray    = vRel / far;
    float ground = groundDistance((mat3(uView) * ray).z);
    float path   = clamp(ground - far, 0.0, MAX_PATH);
    // of the water here and not of what is seen through it, which jumps where a bank hides what is behind it
    float under  = max(vCoast.y, 0.0);
    float there  = smoothstep(0.0, EDGE, path * max(-ray.y, EDGE_LEVEL) + step(NOTHING, ground));
#ifdef WASH
    there = covers * step(far, ground);
#endif

    // ---- The waves -------------------------------------------------------
    float footprint = max(length(dx), length(dy));
    vec2  slope = vec2(0.0);
    float rough = seaRoughness(), much = 0.0;
    for (int size = 0; size < 4; size++) {
        vec4  one  = textureGrad(waveSlopes, vec3(waveAt(vRest, size), size), dx / waveTile(size), dy / waveTile(size));
        float some = vStrength[size];
        slope += some * one.xy;
        // what is too small to be seen one by one makes it rough
        rough += some * some * max(one.z - dot(one.xy, one.xy), 0.0);
        // foam grows less than waves do, or a rough sea would be white all over
        much  += one.w * some * pow(mix(OPEN_SEA_HEIGHT.x, OPEN_SEA_HEIGHT.y, vOut.z), -0.65);
    }
    Coast   coast   = Coast(vCoast.x, normalize(vOut.xy + 1e-6), vCoast.y, vCoast.z, vCoast.w, vOut.z);
    much *= 1.0 + OPEN_SEA_EXTRA_FOAM * coast.share * coast.rough;
    Breaker breaker = breakerAt(vRest, coast, 1.0 - 0.6 * smoothstep(0.5, 2.5, footprint), footprint);
    vec3 n = normalize(vec3(-slope.x, 1.0 - breaker.steep.y, -slope.y) - breaker.steep.x * vec3(coast.out_.x, 0.0, coast.out_.y));
    slope += coast.out_ * breaker.steep.x / max(1.0 - breaker.steep.y, 0.35);
    // a side that faces away cannot be seen: it is one that this pixel is too wide for
    float facing = dot(-ray, n);
    float least  = mix(FACES.x, min(FACES.y, max(-ray.y, FACES.x)), coast.share * smoothstep(0.04, 0.25, footprint));
    if (facing < least) {
        n      = normalize(n - ray * (least - facing));
        facing = max(dot(-ray, n), least);
    }

    // ---- The water -------------------------------------------------------
    float sunlit   = mix(CLOUDY, 1.0, cloudLight(vRel));
    float daylight = AMBIENT + DIFFUSE * max(uSunDir.y, 0.0) * sunlit;
    float shade    = clamp(1.0 - WAVE_THICK.y * breaker.steep.x * dot(coast.out_, uSunDir.xz) * 2.0, 0.6, 1.4);
    vec3  filtered = displayed(exp(-(path + WAVE_THICK.x * max(breaker.rise, 0.0) * smoothstep(0.0, 1.0, path)) * seaToRiver(EXTINCTION, RIVER_EXTINCTION, asRiver))) * min(shade, 1.0);
    vec3  body     = seaColour(under);
    float behind   = max(dot(normalize(ray.xz + 1e-5), normalize(uSunDir.xz + 1e-5)), 0.0);
    float crest    = smoothstep(CREST_RISE.x, CREST_RISE.y, vRise + breaker.rise + CREST_RISE.z * dot(slope, normalize(ray.xz + 1e-5)));
    body  = body * mix(CREST_TONE.x, CREST_TONE.y, crest) + CREST_COLOR * crest * crest * mix(CREST_ALWAYS, 1.0, behind * behind * sunlit);
    body += THIN_COLOR * breaker.thin * mix(0.45, 1.0, behind * sunlit);
    much  = smoothstep(FOAM_FROM.x, FOAM_FROM.y, much + FOAM_FROM.z * smoothstep(0.2, 2.0, footprint));
    much  = 1.0 - (1.0 - much) * (1.0 - breaker.foam);
    body  = seaToRiver(body, RIVER_COLOR, asRiver);
    body  = mix(body, FOAM_UNDER, 0.55 * smoothstep(0.0, 0.5, much));
    vec3  added = displayed(body) * (1.0 - filtered) * daylight * shade;

    // ---- Reflection ------------------------------------------------------
    float sigma   = sqrt(rough);
    float fresnel = seaFresnel(facing, rough);
    vec3 mirrored = reflect(ray, n);
    mirrored.y    = abs(mirrored.y) + sigma * (1.0 - facing);
    mirrored      = normalize(mirrored);
    vec3 sky  = mix(skyGradient(mirrored, uTimeOfDay), CLOUD_RGB * min(0.35 + daylight, 1.0) * smoothstep(-0.2, 0.25, uSunDir.y),
                    uWind.w * uClouds.x * uClouds.x);
    added     = mix(added, sky, fresnel);
    filtered *= 1.0 - fresnel;

    // The sun, by the share of the waves that lean just so that they mirror it
    if (uSunDir.y > 0.0) {
        vec3  half_ = normalize(uSunDir - ray);
        vec2  off   = -half_.xz / half_.y - slope;
        float share = exp(-dot(off, off) / rough) / (3.14159 * rough);
        float shine = SEA_FRESNEL_BASE + (1.0 - SEA_FRESNEL_BASE) * pow(1.0 - max(dot(half_, -ray), 0.0), 5.0);
        float up    = half_.y * half_.y;
        float sun   = GLITTER * shine * share / (up * up * max(facing, 0.08)) * sunlit * sunlit * smoothstep(0.0, 0.06, uSunDir.y);
        added += uSunColor * min(pow(sun, 1.0 / GAMMA) * smoothstep(0.0, 0.02, sun), GLITTER_MOST);
    }

    // ---- Foam ------------------------------------------------------------
    float white = FOAM_THICK * foamAt(much, footprint, dx, dy);
    added     = mix(added, FOAM_COLOR * (0.18 + 0.85 * daylight), white);
    filtered *= 1.0 - white;

    // ---- Haze, as the terrain has it -------------------------------------
    float haze = hazeOver(far);
    added     = mix(added, horizonColor(uTimeOfDay, ray), haze);
    filtered *= 1.0 - haze;

    // Alphas that leave the target's alpha as it is.
    light   = vec4(added * there, 0.0);
    through = vec4(mix(vec3(1.0), filtered, there), 1.0);
}
