#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"

// Defines supplied by WaterShader: RING_VERTS, LOD_COUNT

in ivec3 aSquare;    // xy: world step of the square's first corner, z: its ring

layout(binding = 8) uniform sampler2DArray groundWater;    // x: metres above the ground, yz: flow, metres a second, w: 0 to 1 how much is left of it where it runs out into the sea, and on to 2 in the middle of a spring

const int SIDE = 17;    // vertices along each side of a square

// White water comes from this speed on and is whole at the other, in metres a second.  On the level water runs at most at 0.66, at the outside
// of a bend, so it takes a slope: a fall of 1 in 13 makes the first streaks and one of 1 in 4 rapids.
const vec2  WHITE_SPEED = vec2(0.80, 2.00);
const float WHITE_LASTS = 26.0;    // metres downstream after which a third of it is left
const float LOOK_BACK   = 8.0;     // metres of each step upstream, to see what drifts down from there
const int   LOOKS       = 6;

// The water over a spring is pushed up: metres that it bulges, and that this comes and goes by.
const float SPRING_RISE = 0.13, SPRING_HEAVES = 0.07;

out vec3 vRelPos;      // camera-relative, world axes
out vec2 vFlow;
out float vHeld;       // 0 to 1: how much is left of it where it runs out into the sea
out float vInland;     // metres to the sea, below 0 in it
out float vWhite;      // 0 to 1: how much white water there is or has drifted here
out float vSpring;     // 0 at the edge of a spring to 1 in its middle
flat out int vRing;

uniform float uClock;    // seconds, 0 to AGAIN

// The level of the water, its flow, and the spring in it.
vec4 waterAt(ivec3 texel) {
    vec4 water = texelFetch(groundWater, texel, 0);
    return vec4(texelFetch(groundHeight, texel, 0).r + water.x, water.yzw);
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
    vec4  water = waterAt(ringTexel(ring, cell));
    vInland     = texelFetch(groundHeight, ringTexel(ring, cell), 0).b;
    // as the ground does, see ringGround
    float t     = morphOf(ring, cell);
    if (t > 0.0) {
        ivec2 step = uRingOrigins[ring].xy + cell, c = step >> 1, odd = step & 1;
        ivec3 one = ivec3((c + ivec2(0, odd.y)) & (NV - 1), ring + 1), two = ivec3((c + ivec2(odd.x, 0)) & (NV - 1), ring + 1);
        water   = mix(water, 0.5 * (waterAt(one) + waterAt(two)), t);
        vInland = mix(vInland, 0.5 * (texelFetch(groundHeight, one, 0).b + texelFetch(groundHeight, two, 0).b), t);
    }
    vSpring     = max(water.w - 1.0, 0.0);
    vHeld       = min(water.w, 1.0);
    float turns = 6.2831853 * uClock / float(AGAIN);
    // two beats that never fall together for long
    vec2  world  = vec2((uRingOrigins[ring].xy + cell) & 1023) * uRings[ring].z;
    float heaves = 0.6 * sin(turns * 2150.0 + 0.9 * world.x) + 0.4 * sin(turns * 3470.0 - 1.1 * world.y);
    water.x    += smoothstep(0.45, 1.0, vSpring) * (SPRING_RISE + SPRING_HEAVES * heaves);
    vRelPos     = vec3(at.x, water.x - uCameraPos.y, at.y);
    vFlow       = water.yz;
    // while a ring slides onto the coarser one it takes over what is white there too
    vWhite      = whiteAt(ring, at, water.yz);
    if (t > 0.0) vWhite = mix(vWhite, whiteAt(ring + 1, at, water.yz), t);
    vRing       = ring;
    gl_Position = uProjection * (uView * vec4(vRelPos, 1.0));
}