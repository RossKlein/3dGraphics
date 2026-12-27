#version 460 core
#include "common/frame.glsl"
#include "common/shadow.glsl"
#include "grass/noise.glsl"
#include "grass/gallery.glsl"
#include "grass/kinds.glsl"
#include "grass/placing.glsl"

// The clumps of the gallery's beds.  Defines supplied by GrassPlaceShader: GRASS_BEDS there are.

layout(location = 70) uniform vec4 beds[GRASS_BEDS];     // least and greatest xz
layout(location = 130) uniform vec4 mores[GRASS_BEDS];    // metres between clumps, shape, the ground's colour as a number

void main() {
    ivec4 tile  = tiles[gl_WorkGroupID.x];
    int   kind  = tile.z;
    vec4  bed   = beds[tile.w], more = mores[tile.w];
    int   shape = int(more.y);
    ivec2 cell  = tile.xy + ivec2(gl_LocalInvocationID.xy);
    vec2  pos   = middleOf(cell, more.x, shape == SINGLE ? 0.0 : 1.7);
    vec3  foot  = vec3(pos.x - uCameraPos.x, -uCameraPos.y, pos.y - uCameraPos.z);
    if (!inSight(foot + vec3(0.0, 0.5 * HIGH, 0.0), HIGH + 1.5)) return;

    float size = 1.0, some = DENSITY;
    if (shape == SINGLE) {
        some = 1.0;
        if (any(lessThan(pos, bed.xy)) || any(greaterThan(pos, bed.zw))) return;
    } else {
        float inside = inBed(bed, pos);
        if (inside <= 0.0) return;
        size = smoothstep(-0.6, 1.4, inside);
        gather(kind, pos, 0.0, some, size);
        if (shape == SHORE) {
            float dense = fromSand(bed, pos);
            some *= dense;
            size *= 0.6 + 0.4 * dense;
        } else if (shape == POOL) {
            float out_ = fromPool(bed, pos);
            some *= smoothstep(0.66, 0.86, out_) * (1.0 - smoothstep(1.20, 1.75, out_));
            size *= 1.0 - 0.45 * smoothstep(1.0, 1.6, out_);
        } else if (shape == STANDS) {
            float in_ = standsAt(pos, 0.0);
            some *= in_;
            size *= 0.45 + 0.55 * in_;
        }
    }
    if (rnd(cell, 4) >= some) return;

    const vec3 UP = vec3(0.0, 1.0, 0.0);
    float lit = sunShadow(foot + 0.3 * HIGH * size * UP, UP) * (shape == SHADED ? dapples(pos) : 1.0);
    int   rgb = int(more.z);
    place(kind, cell, pos, foot, size, UP, vec3(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255) / 255.0, lit, 1.0);
}