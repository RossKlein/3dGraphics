#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/shadow.glsl"
#ifdef FADING
#include "common/dither.glsl"
flat in vec2 vShare;  // from and to which threshold of the dither this version of the tree has the pixels
#endif

// Defines supplied by TreeShader: BARK_METRES that a texture covers, BARK_SLOPE that a full channel of it stands for,
// FADING for trees that are only partly there.

const float SEAM = 0.14;                          // where two ends of the bark meet, the band within which both show
const vec3  MOSS = vec3(0.27, 0.33, 0.14);

in vec3 vRelPos;
in vec3 vNormal;
in vec2 vUv;          // metres round and along the wood
in vec3 vMore;        // the first of those as from the other side, how much that counts, how open to the sky

layout(binding = 0) uniform sampler2DArray colours;    // and in the fourth channel the height
layout(binding = 1) uniform sampler2DArray slopes;

layout(location = 1) uniform int   covering; // which of the textures; negative for a plain colour, or OWN
#ifdef COPIES
flat in int vBark;                           // that of this tree
#endif
layout(location = 2) uniform vec3  plain;
layout(location = 3) uniform float moss;     // how much of it there is

out vec4 outColor;

void main() {
    vec3 n      = normalize(vNormal);
    vec3 dpdx   = dFdx(vRelPos), dpdy = dFdy(vRelPos);
    vec3 facet  = normalize(cross(dpdx, dpdy));
    sunReach    = sunShadow(vRelPos, dot(facet, vRelPos) > 0.0 ? -facet : facet);

    int layer = covering;
#ifdef COPIES
    if (covering == OWN) layer = vBark;
#endif
    vec3 colour = plain;
    if (layer >= 0) {
        vec2 dx = dFdx(vUv), dy = dFdy(vUv);
        vec4 c  = textureGrad(colours, vec3(vUv / BARK_METRES, layer), dx / BARK_METRES, dy / BARK_METRES);
        vec2 s  = textureGrad(slopes, vec3(vUv / BARK_METRES, layer), dx / BARK_METRES, dy / BARK_METRES).rg;
        if (vMore.y > 0.001) {
            // The higher of the two ends shows, which gives a ragged edge and not a blur.
            vec3  at = vec3(vec2(vMore.x, vUv.y) / BARK_METRES, layer);
            vec4  c2 = textureGrad(colours, at, dx / BARK_METRES, dy / BARK_METRES);
            float t  = vMore.y, over = t + 2.0 * t * (1.0 - t) * (c2.a - c.a);
            float w  = clamp((over - 0.5) / SEAM + 0.5, 0.0, 1.0);
            c = mix(c, c2, w);
            s = mix(s, textureGrad(slopes, at, dx / BARK_METRES, dy / BARK_METRES).rg, w);
        }
        colour = c.rgb * mix(0.72, 1.12, c.a);

        // Moss lies where rain stays: on what looks up, in patches, first in the hollows of the bark.
        if (moss > 0.0) {
            float patches = textureLod(colours, vec3(vUv.yx * vec2(0.031, 0.047), layer), 3.0).a - 0.5;
            float high    = uCameraPos.y + vRelPos.y;
            float wet     = 0.70 * n.y + 0.42 * exp(-0.45 * max(high, 0.0)) + 2.2 * patches - 0.55 * (c.a - 0.5);
            float grown   = moss * smoothstep(0.30, 0.75, wet);
            colour = mix(colour, MOSS * (0.65 + 0.8 * c.a), 0.75 * grown);
            s      = mix(s, vec2(128.0 / 255.0), 0.45 * grown);
        }

        // The slope over the bark as a gradient over the surface.
        vec2  slope = (s * (255.0 / 127.5) - 1.0) * BARK_SLOPE;
        float hx = dot(slope, dx), hy = dot(slope, dy);
        vec3  r1 = cross(dpdy, n), r2 = cross(n, dpdx);
        float det = dot(dpdx, r1);
        vec3  bent = abs(det) * n - sign(det) * (hx * r1 + hy * r2);
        if (dot(bent, bent) > 1e-20) n = normalize(bent);
    }

#ifdef FADING
    // Not sooner: differences to a pixel that is gone are not defined.
    if (!ditheredIn(vShare, gl_FragCoord.xy)) discard;
#endif

    vec3  lit  = sunAndSky(n, 1.0) * colour * mix(0.30, 1.0, vMore.z);
    float haze = 1.0 - exp(-max(0.0, length(vRelPos) - uHazeStart) * uHazeDensity);
    outColor = vec4(mix(lit, horizonColor(uTimeOfDay, vRelPos), clamp(haze, 0.0, 1.0)), hideableLight(haze));
}