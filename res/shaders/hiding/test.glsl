#version 460 core
#include "tree/record.glsl"
// Which parts of many trees can be seen, by the depth of what was drawn before them.  Each of two rounds adds to the lists of the commands
// the trees of which their part can: the first goes by the last frame's picture, and the second looks again at all that the first left out,
// by what this frame has drawn by then.  So nothing is left out that shows.
// A round has two steps: whole trees, which put their parts in a queue unless all of the tree is hidden, and then those parts.
// For the shadow map there is SUN: what casts nowhere that a shadow is needed is left out, by the marks of shadow/marks.glsl, and in one round.
// Defines supplied by HidingShader: TILE, LEVELS; SECOND for the second round; PARTS for the second step; SUN.

layout(local_size_x = 64) in;

struct Command { uint indices; uint count; uint firstIndex; int baseVertex; uint start; };
struct Queued { uint tree; uint command; uint part; uint unused; };

layout(std430, binding = 1) writeonly buffer Seen { uint seen[]; };
layout(std430, binding = 2) buffer Counts { uint counts[]; };            // how many each command has in the list
layout(std430, binding = 7) readonly buffer Given { Command given[]; };
layout(std430, binding = 8) writeonly buffer Owners { uint owners[]; };  // the command of each place in the list

#ifdef PARTS
struct Part { vec4 middle; vec4 reach; };    // on a tree that is neither turned nor stretched
layout(std430, binding = 3) readonly buffer Queue { uint waiting; uint none[3]; Queued queue[]; };
layout(std430, binding = 4) readonly buffer Trees { Tree trees[]; };
layout(std430, binding = 6) readonly buffer Parts { Part parts[]; };
#if !defined(SECOND) && !defined(SUN)
layout(std430, binding = 9) buffer Again { uint waitingAgain; uint noneAgain[3]; Queued again[]; };    // the queue of the second round
#endif
#else
// The box round a tree, from the camera
struct Thing {
    vec3 middle;
    uint kind;
    vec3 reach;         // to its sides
};
// Trees that have the same parts.  Of its wood, its vines and its leaves: the command of the first part, that part, and how many there are
struct Kind { uvec4 runs[3]; };
layout(std430, binding = 0) readonly buffer Things { Thing things[]; };
layout(std430, binding = 3) buffer Queue { uint waiting; uint none[3]; Queued queue[]; };
layout(std430, binding = 5) readonly buffer Kinds { Kind kinds[]; };
#ifndef SUN
layout(std430, binding = 9) buffer Left { uint left[]; };                // 1 for trees that the first round left out
#endif
#endif

layout(location = 0) uniform int  count;     // of trees, or the most parts that the queue can have

#ifdef SUN
layout(binding = 0) uniform sampler2DArray needed;  // see shadow/widen.glsl
layout(location = 1) uniform vec4 rows[3];          // of the layer, as in common/shadowbox.glsl
layout(location = 4) uniform vec3 sunlit;           // how many pieces the layer has along a side, which layer it is, and 1 if all of it is needed

bool shows(vec3 middle, vec3 reach) {
    vec3 p    = vec3(dot(rows[0], vec4(middle, 1.0)), dot(rows[1], vec4(middle, 1.0)), dot(rows[2], vec4(middle, 1.0)));
    vec3 over = vec3(dot(abs(rows[0].xyz), reach), dot(abs(rows[1].xyz), reach), dot(abs(rows[2].xyz), reach));
    vec2 low  = max((p.xy - over.xy) * sunlit.x, 0.0), high = min((p.xy + over.xy) * sunlit.x, sunlit.x - 0.001);
    if (any(greaterThan(low, high))) return false;
    if (sunlit.z > 0.5) return true;

    // It is flattened onto the near side of the box if it is beyond that, and 0 is where nothing is needed
    float depth = max(p.z - over.z, 1e-7);
    ivec2 from  = ivec2(low), to = ivec2(high);
    int   wide  = max(to.x - from.x, to.y - from.y) + 1;
    int   level = clamp(findMSB(max(wide - 1, 1)) - 1, 0, LEVELS - 1);      // three to five pieces across
    from >>= level;
    to   >>= level;
    for (int y = from.y; y <= to.y; y++) {
        for (int x = from.x; x <= to.x; x++) {
            if (texelFetch(needed, ivec3(x, y, int(sunlit.y)), level).r >= depth) return true;
        }
    }
    return false;
}
#else
layout(binding = 0) uniform sampler2D furthest;     // see depths.glsl
// The camera that the depth was seen by
layout(location = 1) uniform vec3 right;
layout(location = 2) uniform vec3 up;
layout(location = 3) uniform vec3 back;
layout(location = 4) uniform vec4 lens;             // of its projection: across, up, and two for the depth
layout(location = 5) uniform vec3 moved;            // metres that the camera of now is from it
layout(location = 6) uniform vec2 pixels;

const float CLOSE = 1.5;      // metres before the camera from which on a box is taken to be seen
const float EDGE  = 1.0;      // pixels that the smoothing over time shifts the picture by, at the most

bool shows(vec3 middle, vec3 reach) {
    middle += moved;
    vec2  low = vec2(1e9), high = vec2(-1e9);
    float close = 1e9;
    for (int k = 0; k < 8; k++) {
        vec3  p    = middle + reach * vec3(ivec3(k & 1, k >> 1 & 1, k >> 2) * 2 - 1);
        float away = -dot(back, p);
        if (away < CLOSE) return true;
        vec2  at   = (vec2(dot(right, p), dot(up, p)) * lens.xy / away * 0.5 + 0.5) * pixels;
        low   = min(low, at);
        high  = max(high, at);
        close = min(close, away);
    }
    low  = max(low - EDGE, vec2(0.0));
    high = min(high + EDGE, pixels - 1.0);
    // Wholly beside the picture.  Of the last one nobody knows what was there, so the second round has to look.
    if (any(greaterThan(low, high))) return false;

    float depth = (lens.w / close - lens.z) * 0.5 + 0.5;
    ivec2 from  = ivec2(low) / TILE, to = ivec2(high) / TILE;
    int   wide  = max(to.x - from.x, to.y - from.y) + 1;
    int   level = clamp(findMSB(max(wide - 1, 1)) - 1, 0, LEVELS - 1);      // three to five pieces across
    from >>= level;
    to   >>= level;
    for (int y = from.y; y <= to.y; y++) {
        for (int x = from.x; x <= to.x; x++) {
            if (texelFetch(furthest, ivec2(x, y), level).r >= depth) return true;
        }
    }
    return false;
}
#endif

#ifdef PARTS
// The box of a part on a tree, by what tree/vertex.glsl does with it.
bool shows(Part part, Tree tree) {
    float tall   = tree.place.w, c = tree.turn.x, s = tree.turn.y;
    vec3  middle = vec3(c * part.middle.x + s * part.middle.z, part.middle.y * tall, c * part.middle.z - s * part.middle.x);
    vec3  reach  = vec3(abs(c) * part.reach.x + abs(s) * part.reach.z, part.reach.y * tall, abs(c) * part.reach.z + abs(s) * part.reach.x);
    vec2  span   = abs(middle.xz) + reach.xz;
    if (part.middle.y - part.reach.y < ROOTS) reach.y += dot(abs(tree.share.zw), span);
    // its lean at the lowest and at the highest of it
    vec2  up     = max(vec2(middle.y - reach.y, middle.y + reach.y), 0.0);
    vec2  turned = tree.lean.w * (1.0 - exp(-up / tree.lean.w)), foot = -tree.share.zw * tree.lean.z;
    middle.xz   += 0.5 * (tree.lean.xy * (up.x + up.y) + foot * (turned.x + turned.y));
    reach.xz    += 0.5 * (abs(tree.lean.xy) * (up.y - up.x) + abs(foot) * (turned.y - turned.x));
    // and the wind, see common/wind.glsl
    float far    = length(span);
    reach       += vec3(0.1 + 0.035 * far + up.y * up.y / 12000.0, 0.1 + 0.015 * far, 0.1 + 0.035 * far + up.y * up.y / 12000.0);
    return shows(tree.place.xyz + middle, reach);
}
#endif

void show(uint tree, uint command) {
    uint place = given[command].start + atomicAdd(counts[command], 1u);
    seen[place]   = tree;
    owners[place] = command;
}

#ifdef PARTS
void main() {
    uint i = gl_GlobalInvocationID.x;
    if (i >= min(waiting, uint(count))) return;
    Queued one = queue[i];
    if (shows(parts[one.part], trees[one.tree])) {
        show(one.tree, one.command);
        return;
    }
#if !defined(SECOND) && !defined(SUN)
    uint at = atomicAdd(waitingAgain, 1u);
    again[at] = one;
#endif
}
#else
void main() {
    uint i = gl_GlobalInvocationID.x;
    if (i >= uint(count)) return;
#ifdef SECOND
    if (left[i] == 0u) return;
#endif
    bool there = shows(things[i].middle, things[i].reach);
#if !defined(SECOND) && !defined(SUN)
    left[i] = there ? 0u : 1u;
#endif
    if (!there) return;
    Kind kind = kinds[things[i].kind];
    for (int m = 0; m < 3; m++) {
        uvec4 run = kind.runs[m];
        if (run.z == 0u) continue;
        // one part is all of it
        if (run.z == 1u) {
            show(i, run.x);
            continue;
        }
        uint at = atomicAdd(waiting, run.z);
        for (uint k = 0u; k < run.z; k++) queue[at + k] = Queued(i, run.x + k, run.y + k, 0u);
    }
}
#endif