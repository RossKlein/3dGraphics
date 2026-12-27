#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"

// Defines supplied by WaterShader: RING_VERTS, LOD_COUNT

in ivec3 aSquare;    // xy: world step of the square's first corner, z: its ring

layout(binding = 8) uniform sampler2DArray groundWater;    // x: metres above the ground, yz: flow, metres a second

const int SIDE = 17;    // vertices along each side of a square

// White water comes from this speed on and is whole at the other, in metres a second.  On the level water runs at most at 0.66, at the outside
// of a bend, so it takes a slope: a fall of 1 in 13 makes the first streaks and one of 1 in 4 rapids.
const vec2  WHITE_SPEED = vec2(0.80, 2.00);
const float WHITE_LASTS = 26.0;    // metres downstream after which a third of it is left
const float LOOK_BACK   = 8.0;     // metres of each step upstream, to see what drifts down from there
const int   LOOKS       = 6;

out vec3 vRelPos;      // camera-relative, world axes
out vec2 vFlow;
out float vLevel;      // metres above the sea
out float vWhite;      // 0 to 1: how much white water there is or has drifted here
flat out int vRing;

// The level of the water and its flow.
vec3 waterAt(ivec3 texel) {
    vec3 water = texelFetch(groundWater, texel, 0).xyz;
    return vec3(texelFetch(groundHeight, texel, 0).r + water.x, water.yz);
}

// The flow between the points of a ring, or of the next one where this one does not reach.
vec2 flowBetween(int ring, vec2 rel) {
    vec2 at = (rel - uRings[ring].xy) / uRings[ring].z + float(NV / 2);
    if (ring + 1 < LOD_COUNT && (any(lessThan(at, vec2(0.0))) || any(greaterThanEqual(at, vec2(NQ))))) {
        ring++;
        at = (rel - uRings[ring].xy) / uRings[ring].z + float(NV / 2);
    }
    ivec2 low = ivec2(floor(at));
    vec2  in_ = at - vec2(low);
    vec2  a = texelFetch(groundWater, ringTexel(ring, low), 0).yz,               b = texelFetch(groundWater, ringTexel(ring, low + ivec2(1, 0)), 0).yz;
    vec2  c = texelFetch(groundWater, ringTexel(ring, low + ivec2(0, 1)), 0).yz, d = texelFetch(groundWater, ringTexel(ring, low + 1), 0).yz;
    return mix(mix(a, b, in_.x), mix(c, d, in_.x), in_.y);
}

// The most that is made here or upstream, less by how far it has come.
float whiteAt(int ring, vec2 rel, vec2 flow) {
    float most = 0.0, gone = 0.0;
    for (int i = 0; i < LOOKS; i++) {
        float speed = length(flow);
        most = max(most, smoothstep(WHITE_SPEED.x, WHITE_SPEED.y, speed) * exp(-gone / WHITE_LASTS));
        if (speed < 0.02) break;
        rel  -= flow / speed * LOOK_BACK;
        gone += LOOK_BACK;
        flow  = flowBetween(ring, rel);
    }
    return most;
}

void main() {
    int   ring  = aSquare.z;
    ivec2 cell  = clamp(aSquare.xy + ivec2(gl_VertexID / SIDE, gl_VertexID % SIDE) - uRingOrigins[ring].xy, 0, NQ);
    vec2  at    = ringPosition(ring, cell);
    vec3  water = waterAt(ringTexel(ring, cell));
    // as the ground does, see ringGround
    float t     = morphOf(ring, cell);
    if (t > 0.0) {
        ivec2 step = uRingOrigins[ring].xy + cell, c = step >> 1, odd = step & 1;
        water = mix(water, 0.5 * (waterAt(ivec3((c + ivec2(0, odd.y)) & (NV - 1), ring + 1))
                                + waterAt(ivec3((c + ivec2(odd.x, 0)) & (NV - 1), ring + 1))), t);
    }
    vRelPos     = vec3(at.x, water.x - uCameraPos.y, at.y);
    vFlow       = water.yz;
    vLevel      = water.x;
    // while a ring slides onto the coarser one it takes over what is white there too
    vWhite      = whiteAt(ring, at, water.yz);
    if (t > 0.0) vWhite = mix(vWhite, whiteAt(ring + 1, at, water.yz), t);
    vRing       = ring;
    gl_Position = uProjection * (uView * vec4(vRelPos, 1.0));
}