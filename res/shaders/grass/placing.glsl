// Where clumps are placed: a group of TILE by TILE to a tile, each of which stands or not.
// Needs common/frame.glsl, grass/noise.glsl, grass/kinds.glsl.  Defines supplied by GrassKinds: TILE, BINS, NEAR_BINS.
#include "shadow/marks.glsl"

layout(local_size_x = TILE, local_size_y = TILE) in;

layout(std430, binding = 0) writeonly buffer Clumps { Clump clumps[]; };

// Clumps with about as many blades are drawn together, by a command for each such bin.  One more command than there are
// says where the last one's clumps end.
struct Command { uint count, instances, firstIndex; int baseVertex; uint firstInstance; };
layout(std430, binding = 1) buffer Commands { Command commands[BINS + 1]; };

layout(std430, binding = 2) readonly buffer Tiles { ivec4 tiles[]; };    // the first cell, the kind, and whatever else

layout(location = 200) uniform int   most[BINS];    // blades that a bin draws; near by with all of their joints

const float JOINTED    = 1.6;                      // by how much further than all blades are drawn they have all of their joints
const float GUST_SPEED = 0.7;                      // of that of the clouds, as in common/wind.glsl
const float GUST_SIZE  = 13.0;

// Whether any of a sphere can be seen, camera-relative.
bool inSight(vec3 rel, float radius) {
    vec4 clip = uProjection * (uView * vec4(rel, 1.0));
    vec2 side = sqrt(1.0 + vec2(uProjection[0][0], uProjection[1][1]) * vec2(uProjection[0][0], uProjection[1][1]));
    return all(greaterThan(clip.w - abs(clip.xy), -radius * side)) && clip.w > -radius;
}

// The middle of a clump, in metres of the world.
vec2 middleOf(ivec2 cell, float apart, float jitter) {
    return (vec2(cell) + 0.5 + jitter * (vec2(rnd(cell, 1), rnd(cell, 2)) - 0.5)) * apart;
}

// How a kind gathers in patches: changes the share of the clumps that grow, and how tall they are.  lift is 0 on level ground,
// more where there are to be more patches.
void gather(int kind, vec2 pos, float lift, inout float some, inout float size) {
    float gathered = gatheredAt(pos);
    some *= mix(1.0, 2.0 * gathered, GATHER);
    size *= mix(1.0, 0.55 + 0.45 * gathered, GATHER);
    if (PATCHED >= 1.0) return;
    float over = patchField(pos, PATCH, PATCHED, lift);
    some *= mix(STRAYED, 1.0, smoothstep(-0.02, 0.05, over));
    size *= 0.5 + 0.5 * smoothstep(-0.03, 0.14, over);
}

// 0 to 1: where there are stands of tall grass.  more is 0, above it where there are to be more of them and below where fewer.
float standsAt(vec2 pos, float more) { return smoothstep(0.56, 0.68, standsField(pos, more)); }

// Hands a clump on to be drawn.  lit is times the sun that it gets, which light.glsl looks up once there are shadows; here it is only marked where.
void place(int kind, ivec2 cell, vec2 pos, vec3 foot, float size, vec3 normal, vec3 ground, float lit, float lush) {
    lush = round(lush * 15.0) / 15.0;    // as it is handed on
    float whole = bladesOf(kind, lush);
    float dist  = length(foot);
    float share = min(1.0, pow(FULL / dist, THINNING)) * (1.0 - goneAt(dist, RANGE));
    if (share <= 0.0) return;
    // Where less than two blades would be left some clumps go altogether, sinking into the ground one by one, and the others keep two
    float left = 0.5 * share * whole, stays = rnd(cell, 9);
    if (left < 1.0) {
        if (stays >= left) return;
        size *= min(1.0, 8.0 * (left - stays));
    }

    vec2  carried = (pos - GUST_SPEED * uDrift) / GUST_SIZE;
    float gust    = smoothstep(0.25, 0.85, 0.7 * noise(carried, 907) + 0.3 * noise(carried * 2.7, 908));
    gust          = min(gust * (0.25 + 1.3 * uWind.z), 1.0);

    int blades = int(ceil(max(share * whole, 2.0)));
    int bin    = dist < JOINTED * FULL ? 0 : NEAR_BINS;
    while (bin < BINS - 1 && most[bin] < blades) bin++;
    uint first = commands[bin].firstInstance, room = commands[bin + 1].firstInstance - first;
    uint at    = atomicAdd(commands[bin].instances, 1u);
    if (at >= room) {
        atomicAdd(commands[bin].instances, 0xFFFFFFFFu);    // minus one
        return;
    }
    needShadow(sunlitAt(foot, kind, size));
    uvec3 bits = uvec3(round(vec3(lit, 0.5 + 0.5 * normal.xz) * 255.0));
    clumps[first + at] = Clump(foot, packUnorm2x16(vec2(size, LAID > 1.0 ? toneAt(pos, 0.0) : 0.5)), pcg(uint(cell.x) + pcg(uint(cell.y) + pcg(uint(kind)))),
            uint(kind) | bits.x << 4 | bits.y << 12 | bits.z << 20 | uint(lush * 15.0 + 0.5) << 28, packUnorm4x8(vec4(ground, gust)), share);
}