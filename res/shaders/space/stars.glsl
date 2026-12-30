#version 460 core
#include "common/frame.glsl"

// Made up stars, for as long as nobody has fetched the real ones of starmap.glsl: some layers of a grid on the sides of a cube, with one star at most to a cell.

in  vec2 uv;
out vec4 fragColor;

uniform float uZoom;

#include "space/ray.glsl"

const float BRIGHT = 0.10;    // of most of them, where 1 is white
const float MOST   = 6.0;     // and of the brightest
const float SIZE   = 0.75;    // pixels

uvec3 mixed(uvec3 v) {
    v = v * 1664525u + 1013904223u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    return v;
}
vec3 chance(uvec3 v) { return vec3(mixed(v)) / 4294967296.0; }

// cells: to each side of the middle of a face; share: of them that have a star.
vec3 layer(vec3 ray, float cells, float share, uint seed, float wide) {
    vec3  a    = abs(ray);
    int   axis = a.x >= a.y && a.x >= a.z ? 0 : a.y >= a.z ? 1 : 2;
    vec3  on   = axis == 0 ? ray.xyz : axis == 1 ? ray.yzx : ray.zxy;    // the first is what the face looks along
    vec2  cell = floor(on.yz / abs(on.x) * cells);
    uvec3 id   = uvec3(ivec3(ivec2(cell) + 4096, axis * 2 + (on.x > 0.0 ? 1 : 0)));
    id.z += 8u * seed;
    vec3  one  = chance(id), two = chance(id + uvec3(0u, 0u, 4096u));
    if (two.x > share) return vec3(0.0);
    // well inside its cell, as the next one does not know of it
    vec2  at   = (cell + 0.25 + 0.5 * one.xy) / cells;
    float off  = length(cross(vec3(sign(on.x), at) / length(vec3(1.0, at)), on)) / (SIZE * wide);
    float light = min(BRIGHT * pow(one.z + 1e-3, -0.8), MOST) * exp(-off * off);
    return light * mix(vec3(1.0, 0.80, 0.60), vec3(0.72, 0.84, 1.0), smoothstep(0.1, 0.9, two.y));
}

void main() {
    vec3  ray  = rayAt(uv, uZoom), light;
    float wide = pixelWide(uv) / uZoom;
    light  = layer(ray, 14.0, 0.5, 1u, wide) * 1.6;
    light += layer(ray, 40.0, 0.5, 2u, wide) * 0.7;
    light += layer(ray, 90.0, 0.4, 3u, wide) * 0.3;
    fragColor = vec4(encoded(light), 1.0);
}
