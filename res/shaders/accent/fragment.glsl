#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/shadow.glsl"
#include "common/hash.glsl"
#ifdef FADING
#include "common/dither.glsl"
#endif

// Every kind of skin in one shader, so that a bush with its wood and leaves is one draw.
// Defines supplied by AccentShader: BARK_METRES that a bark covers, BARK_SLOPE and LEAF_SLOPE that a full channel of the
// slopes stands for; DEPTH for depth alone.

// As Skin.Kind has them.
const int BARK = 0, PICTURE = 1, PLAIN = 2, GRAIN = 3, MOSS = 4;

in vec3 vRelPos;
in vec3 vAt;            // metres from its foot
in vec3 vNormal;
in vec2 vUv;            // metres over wood, from the middle over grain, 0 to 1 over a picture
in vec4 vColour;        // and how open to the sky
in vec2 vMore;          // moss or how withered, roughness
flat in ivec2 vSkin;    // kind and layer

// damp: -1 to 1, of the ground that it grows on
#ifdef COPIES
flat in float vDamp;
flat in float vTone;    // -1 to 1, darker or lighter than others
flat in vec2  vShare;
#define damp vDamp
const float TONE = 0.13;
#else
layout(location = 2) uniform float damp;
#endif

layout(binding = 0) uniform sampler2DArray barks;       // and in the fourth channel the height
layout(binding = 1) uniform sampler2DArray barkSlopes;
layout(binding = 2) uniform sampler2DArray pictures;    // and in the fourth channel whether there is anything
layout(binding = 3) uniform sampler2DArray pictureSlopes;

const vec3  THROUGH = vec3(0.95, 1.15, 0.30);    // as in tree/leaf.glsl
const float GLOW    = 0.30;
const vec3  GREEN   = vec3(0.29, 0.37, 0.14);    // of moss on wood
const vec3  PARCHED = vec3(1.14, 1.01, 0.72), LUSH = vec3(0.86, 0.98, 0.88);

out vec4 outColor;

float noise3(vec3 p, int seed) {
    ivec3 i = ivec3(floor(p)) + seed * 57;
    vec3  f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(rockHash(i),                  rockHash(i + ivec3(1, 0, 0)), f.x),
                   mix(rockHash(i + ivec3(0, 1, 0)), rockHash(i + ivec3(1, 1, 0)), f.x), f.y),
               mix(mix(rockHash(i + ivec3(0, 0, 1)), rockHash(i + ivec3(1, 0, 1)), f.x),
                   mix(rockHash(i + ivec3(0, 1, 1)), rockHash(i + ivec3(1, 1, 1)), f.x), f.y), f.z);
}

// 0 to 1: hummocks of some 20 cm with tufts on them.  fine is 0 where a pixel is too large to show the tufts.
float mossHeight(vec3 p, float fine) { return 0.62 * noise3(p * 5.0, 1) + 0.38 * mix(0.5, noise3(p * 17.0, 2), fine); }

void main() {
    // All differences before anything is thrown away: to a pixel that is gone they are not defined.
    vec2 dx = dFdx(vUv), dy = dFdy(vUv);
    int  kind = vSkin.x, layer = vSkin.y;
#ifdef DEPTH
    if (kind == PICTURE && textureGrad(pictures, vec3(vUv, layer), dx, dy).a < 0.5) discard;
#ifdef FADING
    if (!ditheredIn(vShare, gl_FragCoord.xy)) discard;
#endif
#else
    vec3  dpdx = dFdx(vRelPos), dpdy = dFdy(vRelPos);
    float footprint = max(length(dpdx), length(dpdy));
    vec3  n = normalize(vNormal), facet = normalize(cross(dpdx, dpdy));
    float open = vColour.a, glow = 0.0, grown = 0.0;
    vec3  colour = vColour.rgb;

    if (kind == PICTURE) {
        vec4 leaf  = textureGrad(pictures, vec3(vUv, layer), dx, dy);
        vec2 slope = (textureGrad(pictureSlopes, vec3(vUv, layer), dx, dy).rg * (255.0 / 127.5) - 1.0) * LEAF_SLOPE;
        if (leaf.a < 0.5) discard;
        sunReach  = sunShadow(vRelPos, uSunDir);
        float det = dx.x * dy.y - dx.y * dy.x;
        if (abs(det) > 1e-14) {
            vec3 right = normalize((dpdx * dy.y - dpdy * dx.y) * sign(det));
            vec3 up    = normalize((dpdy * dx.x - dpdx * dy.x) * sign(det));
            n = normalize(n - 0.9 * (slope.x * right + slope.y * up));
        }
        // deeper hollows between the leaves than the picture has
        leaf.rgb *= mix(0.68, 1.20, smoothstep(0.08, 0.42, dot(leaf.rgb, vec3(0.3, 0.6, 0.1))));
        colour = leaf.rgb * colour * (255.0 / 128.0) * (damp < 0.0 ? mix(vec3(1.0), PARCHED, -damp) : mix(vec3(1.0), LUSH, damp));
        colour = mix(colour, mix(vec3(dot(colour, vec3(0.45, 0.45, 0.1))), vec3(0.50, 0.35, 0.19), 0.60) * 1.05, vMore.x);
        glow   = GLOW * (1.0 - 0.6 * vMore.x);
        open   = mix(0.30, 1.0, open);
    } else {
        sunReach = sunShadow(vRelPos, dot(facet, vRelPos) > 0.0 ? -facet : facet);
        open     = mix(0.25, 1.0, open);
        float mossy = vMore.x * (1.0 + 0.35 * damp), low = 0.5;    // low: how high the wood is there, moss begins in its hollows
        if (kind == BARK) {
            vec4 c = textureGrad(barks, vec3(vUv / BARK_METRES, layer), dx / BARK_METRES, dy / BARK_METRES);
            vec2 s = (textureGrad(barkSlopes, vec3(vUv / BARK_METRES, layer), dx / BARK_METRES, dy / BARK_METRES).rg * (255.0 / 127.5) - 1.0) * BARK_SLOPE;
            vec3 wood = c.rgb * mix(0.72, 1.12, c.a);
            // sun and rain take the colour out of dead wood and leave its grain
            wood   = mix(wood, vec3(0.70, 0.67, 0.62) * mix(0.55, 1.15, dot(wood, vec3(0.8))), vMore.y);
            colour = wood * colour * (255.0 / 128.0);
            low    = c.a;
            float hx = dot(s, dx), hy = dot(s, dy);
            vec3  r1 = cross(dpdy, n), r2 = cross(n, dpdx);
            float det  = dot(dpdx, r1);
            vec3  bent = abs(det) * n - sign(det) * (hx * r1 + hy * r2);
            if (dot(bent, bent) > 1e-20) n = normalize(bent);
        } else if (kind == GRAIN) {
            float far   = length(vUv), wave = 0.05 * noise3(vec3(vUv * 6.0, 1.0), 3);
            float rings = 0.5 + 0.5 * sin((far + wave) * 150.0);
            rings = mix(rings, 0.5, smoothstep(0.008, 0.03, footprint));
            float turn  = atan(vUv.y, vUv.x) * 9.0;
            float crack = smoothstep(0.80, 0.90, noise3(vec3(turn, turn * 0.3, far * 1.5), 4));
            colour *= mix(0.80, 1.10, rings) * mix(1.0, 0.45, crack) * (0.85 + 0.3 * noise3(vAt * 9.0, 5));
        } else if (kind == PLAIN) {
            float specks = 0.6 * noise3(vAt * 7.0, 6) + 0.4 * mix(0.5, noise3(vAt * 31.0, 7), 1.0 - smoothstep(0.01, 0.05, footprint));
            colour *= 1.0 + 1.3 * vMore.y * (specks - 0.5);
            mossy   = 0.0;
        } else {
            grown = 1.0;
        }
        if (grown < 1.0 && mossy > 0.0) {
            float patches = 0.65 * noise3(vAt * 1.1, 8) + 0.35 * noise3(vAt * 4.1, 9);
            grown = min(1.0, mossy) * smoothstep(0.30, 0.62, 0.42 * n.y + 1.15 * (patches - 0.5) + 0.35 * (0.5 - low) + 0.45 * mossy);
        }
        if (grown > 0.0) {
            float fine = 1.0 - smoothstep(0.02, 0.07, footprint);
            float high = mossHeight(vAt, fine);
            const float E = 0.02;
            vec3  up   = (vec3(mossHeight(vAt + vec3(E, 0, 0), fine), mossHeight(vAt + vec3(0, E, 0), fine), mossHeight(vAt + vec3(0, 0, E), fine)) - high) / E;
            up -= dot(up, n) * n;
            float tips  = mix(0.5, noise3(vAt * 46.0, 10), 1.0 - smoothstep(0.006, 0.025, footprint));
            vec3  green = (kind == MOSS ? colour : GREEN) * mix(0.50, 1.28, smoothstep(0.25, 0.75, high)) * mix(0.78, 1.24, tips);
            green  = mix(green, green * vec3(1.25, 1.18, 0.70), 0.5 * smoothstep(0.55, 0.9, high));
            colour = mix(colour, green, grown);
            n      = normalize(n - 0.055 * grown * up);
            glow   = 0.10 * grown;
        }
    }

#ifdef COPIES
    colour *= 1.0 + TONE * vTone;
#endif
    vec3 lit = sunAndSky(n, 1.0) * colour * open;
    if (glow > 0.0) {
        float against = pow(max(dot(normalize(vRelPos), uSunDir), 0.0), 3.0);
        lit += colour * THROUGH * (glow * (0.9 * against + 0.45 * max(-dot(n, uSunDir), 0.0) + 0.12) * sunReach * sunUp() * open);
    }
#ifdef FADING
    // Last, as what is above compares neighbouring pixels.
    if (!ditheredIn(vShare, gl_FragCoord.xy)) discard;
#endif
    float haze = 1.0 - exp(-max(0.0, length(vRelPos) - uHazeStart) * uHazeDensity);
    outColor = vec4(mix(lit, horizonColor(uTimeOfDay, vRelPos), clamp(haze, 0.0, 1.0)), hideableLight(haze));
#endif
}
