#version 460 core
// Which of many things can be seen, by the depth of what was drawn before them.  Each round adds to the lists of their buckets the numbers of
// those that can: the first goes by the last frame's picture, and the second looks again at all that the first left out, by what
// this frame has drawn by then.  So nothing is left out that shows.
// Defines supplied by HidingShader: TILE, LEVELS; SECOND for the second round.

layout(local_size_x = 64) in;

// The box round a thing, from the camera, and the two buckets that it is in.
struct Thing {
    vec3  middle;
    vec3  reach;        // to its sides
    uvec2 bucket;
    uvec2 start;        // where each begins in the list
};
layout(std430, binding = 0) readonly buffer Things { Thing things[]; };
layout(std430, binding = 1) writeonly buffer Seen { uint seen[]; };
layout(std430, binding = 2) buffer Buckets { uint buckets[]; };         // how many of each are in the list
layout(std430, binding = 3) buffer Left { uint left[]; };               // 1 for those that the first round left out

layout(binding = 0) uniform sampler2D furthest;     // see depths.glsl

layout(location = 0) uniform int  count;
// The camera that the depth was seen by
layout(location = 1) uniform vec3 right;
layout(location = 2) uniform vec3 up;
layout(location = 3) uniform vec3 back;
layout(location = 4) uniform vec4 lens;             // of its projection: across, up, and two for the depth
layout(location = 5) uniform vec3 moved;            // metres that the camera of now is from it
layout(location = 6) uniform vec2 pixels;

const float CLOSE = 1.5;      // metres before the camera from which on a box is taken to be seen
const float EDGE  = 1.0;      // pixels that the smoothing over time shifts the picture by, at the most

bool shows(Thing thing) {
    vec3  middle = thing.middle + moved;
    vec2  low = vec2(1e9), high = vec2(-1e9);
    float close = 1e9;
    for (int k = 0; k < 8; k++) {
        vec3  p    = middle + thing.reach * vec3(ivec3(k & 1, k >> 1 & 1, k >> 2) * 2 - 1);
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
    int   level = clamp(findMSB(max(wide - 1, 1)) - 1, 0, LEVELS - 1);      // four or five pieces across
    from >>= level;
    to   >>= level;
    for (int y = from.y; y <= to.y; y++) {
        for (int x = from.x; x <= to.x; x++) {
            if (texelFetch(furthest, ivec2(x, y), level).r >= depth) return true;
        }
    }
    return false;
}

void main() {
    uint i = gl_GlobalInvocationID.x;
    if (i >= uint(count)) return;
#ifdef SECOND
    if (left[i] == 0u) return;
#endif
    Thing thing = things[i];
    bool  there = shows(thing);
#ifndef SECOND
    left[i] = there ? 0u : 1u;
#endif
    if (!there) return;
    seen[thing.start.x + atomicAdd(buckets[thing.bucket.x], 1u)] = i;
    seen[thing.start.y + atomicAdd(buckets[thing.bucket.y], 1u)] = i;
}