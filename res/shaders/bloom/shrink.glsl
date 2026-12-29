#version 460 core
#include "bloom/tuning.glsl"

// Halves a picture, by thirteen places around each pixel, so that a single bright one does not flicker as it moves.  The first time only what is
// brighter than white is kept, as real light.

in  vec2 uv;
out vec3 light;

layout(binding = 0) uniform sampler2D uPicture;
layout(location = 0) uniform bool uFirst;

vec3 lightAt(vec2 at) {
    vec3 colour = max(textureLod(uPicture, at, 0.0).rgb, 0.0);
    if (!uFirst) return colour;
    float bright = dot(colour, vec3(0.2126, 0.7152, 0.0722));
    colour *= min(1.0, BLOOM_MOST / max(bright, 1e-4));
    return pow(colour, vec3(2.2)) * smoothstep(BLOOM_FROM.x, BLOOM_FROM.y, bright);
}

// Four places as one.  The first time what is very bright counts less, or a single pixel of glitter would light up a whole disc.
void add(inout vec3 sum, inout float all, float share, vec3 a, vec3 b, vec3 c, vec3 d) {
    vec3 mean = 0.25 * (a + b + c + d);
    if (uFirst) share /= 1.0 + max(mean.r, max(mean.g, mean.b));
    sum += share * mean;
    all += share;
}

void main() {
    vec2 t = 1.0 / vec2(textureSize(uPicture, 0));
    vec3 a = lightAt(uv + t * vec2(-2, 2)),  b = lightAt(uv + t * vec2(0, 2)),  c = lightAt(uv + t * vec2(2, 2));
    vec3 d = lightAt(uv + t * vec2(-2, 0)),  e = lightAt(uv),                   f = lightAt(uv + t * vec2(2, 0));
    vec3 g = lightAt(uv + t * vec2(-2, -2)), h = lightAt(uv + t * vec2(0, -2)), i = lightAt(uv + t * vec2(2, -2));
    vec3 j = lightAt(uv + t * vec2(-1, 1)),  k = lightAt(uv + t * vec2(1, 1)),  l = lightAt(uv + t * vec2(-1, -1)), m = lightAt(uv + t * vec2(1, -1));
    vec3  sum = vec3(0.0);
    float all = 0.0;
    add(sum, all, 0.5,   j, k, l, m);
    add(sum, all, 0.125, a, b, d, e);
    add(sum, all, 0.125, b, c, e, f);
    add(sum, all, 0.125, d, e, g, h);
    add(sum, all, 0.125, e, f, h, i);
    light = sum / all;
}
