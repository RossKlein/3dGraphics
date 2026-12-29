#version 460 core
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/shadow.glsl"
#include "common/glow.glsl"
#include "common/speed.glsl"
#include "common/gloss.glsl"
#define SURFACE_READ
#include "common/surface.glsl"

// Lights each pixel of the solid world once, in place, by what common/surface.glsl says is there.  The alpha is as common/speed.glsl has it.

out vec4 outColor;

layout(binding = 0) uniform sampler2D uColour;    // drawn to as well, so nothing but the own pixel may be read
layout(binding = 1) uniform sampler2D uShape;
layout(binding = 2) uniform sampler2D uKind;
layout(binding = 3) uniform sampler2D uSceneDepth;
layout(location = 0) uniform bool uOccluded;      // whether things that stand close together darken each other
layout(location = 1) uniform bool uGlossy;        // whether leaves shine
#include "occlusion/around.glsl"

// Where a pixel is, from the camera, along the axes of the world.
vec3 placeOf(ivec2 pixel) {
    // The projection has no far plane, so depth = 1 - near / distance.
    float nearness = (1.0 - texelFetch(uSceneDepth, pixel, 0).r) * -2.0 / uProjection[3][2];
    vec2  ndc      = 2.0 * (vec2(pixel) + 0.5) / vec2(textureSize(uSceneDepth, 0)) - 1.0;
    // The frame may have been drawn shifted by a part of a pixel, see TemporalBlend.
    vec3  seen     = vec3((ndc + uProjection[2].xy) / vec2(uProjection[0][0], uProjection[1][1]), -1.0) / max(nearness, 1e-6);
    return transpose(mat3(uView)) * seen;
}

void main() {
    ivec2   pixel = ivec2(gl_FragCoord.xy);
    vec4    kind  = texelFetch(uKind, pixel, 0);
    vec4    drawn = texelFetch(uColour, pixel, 0);
    Surface s     = surfaceOf(drawn, texelFetch(uShape, pixel, 0).rg, kind);
    // In both cases it says how far it may be darkened.
    if (uOccluded && drawn.a > 0.004) aroundReach = 1.0 - (1.0 - lightFromAround(pixel)) * drawn.a;
    if (s.kind == AS_FINISHED || s.kind == AS_BLOWN) {
        bool blown = s.kind == AS_BLOWN;
        if (aroundReach >= 1.0 && !blown) discard;
        // Colours are encoded, and what is taken off is light.
        outColor = vec4(drawn.rgb * pow(aroundReach, LIGHT_ENCODE), alphaOfSpeed(blown ? speedInWind(uWind.z) : 0.0));
        return;
    }

    vec3 rel = placeOf(pixel);
    lookAround(rel);
    sunReach   = sunShadow(rel, s.facet);
    underCloud = shadeOfClouds(rel);
    vec3 lit = sunAndSky(s.normal, 1.0) * s.colour;
    if (s.kind == AS_GRASS) lit += s.colour * grassGlow(rel) * s.glow;
    bool leaf = s.kind == AS_LEAF || s.kind == AS_DULL;
    if (leaf) lit += s.colour * leafGlow(rel, s.normal) * s.glow;
    if (s.kind == AS_LEAF && uGlossy) {
        // Fresh leaves have a glow of 0.3 and more, withered ones of bushes and moss as little as 0.1, and those are dull.
        float covers = length(rel) * 2.0 / (uProjection[1][1] * float(textureSize(uSceneDepth, 0).y));
        vec3  gloss  = glossOf(rel, s.normal, covers, s.colour) * smoothstep(0.10, 0.28, s.glow);
        lit = pow(pow(lit, vec3(1.0 / LIGHT_ENCODE)) + gloss, vec3(LIGHT_ENCODE));
    }
    if (s.kind == AS_CORAL) lit += s.colour * tipGlow() * s.glow;

    vec3  haze  = hazeOver(length(rel));
    float speed = leaf ? speedInWind(uWind.z) : s.kind == AS_PLAIN ? s.glow : 0.0;
    outColor = vec4(mix(lit, horizonColor(uTimeOfDay, rel), haze), alphaOfSpeed(speed));
}