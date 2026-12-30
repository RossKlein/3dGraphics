// Where the water of the sea is at a place, with all its waves.  For its own grid and for the wash on the beach, so that both agree.
// Needs common/frame.glsl, common/ground.glsl, common/cellnoise.glsl, common/waves.glsl and common/breakers.glsl.  Defines supplied by SeaShader.

layout(binding = 11) uniform sampler2DArray groundSwell;    // x: metres to the land that waves run towards, below 0 before it, y: how much open water they come over, z: how much rougher high land makes the sea

uniform float gridHeight;    // metres above the sea that its grid is made for

const float TURN_   = 6.2831853;
const float STEP    = TURN_ / float(COLUMNS);
#include "common/farland.glsl"
const float GROUND_ENDS = 3900.0;             // metres from the middle of the rings to which they are asked for the depth
const vec2  ROOM_OVER = vec2(10.0, 90.0);     // metres off over which waves may be higher than the camera, which must not dive into them
const float ROOM      = 0.55;                 // of the camera's height, how high they may be before that
const float ASIDE     = 12.0;                 // metres to each side at which is asked which way the shore lies
// Metres between two points of the grid: over the first two the tops of breakers stop hanging over, over the others they get flat, as
// a grid that moves with the camera would make them tremble.  Their light and foam stay.
const vec4  COARSE    = vec4(0.9, 2.6, 9.0, 28.0);

float seaAt(Patch p) {
    return dot(p.weight, vec3(texelFetch(groundHeight, ringTexel(p.ring, p.a), 0).b, texelFetch(groundHeight, ringTexel(p.ring, p.b), 0).b,
                              texelFetch(groundHeight, ringTexel(p.ring, p.c), 0).b));
}

vec3 swellAt(Patch p) {
    return p.weight.x * texelFetch(groundSwell, ringTexel(p.ring, p.a), 0).xyz + p.weight.y * texelFetch(groundSwell, ringTexel(p.ring, p.b), 0).xyz
         + p.weight.z * texelFetch(groundSwell, ringTexel(p.ring, p.c), 0).xyz;
}

float swellAt(vec2 at) {
    Patch p = patchAt(at);
    return p.ring < 0 ? 2600.0 : -swellAt(p).x;
}

Coast coastAt(vec2 at, Patch here, float depth, float far) {
    float sea   = -seaAt(here);    // from any land
    vec3  swell = swellAt(here);
    Coast coast = Coast(-swell.x, vec2(1.0, 0.0), depth, 0.0, smoothstep(OPEN_WATER_NEEDED.x, OPEN_WATER_NEEDED.y, swell.y), roughness(at, swell.z, 0.0));
    if (sea > SHORE_WAVES_WITHIN.y || sea < -130.0) return coast;
    float aside = max(ASIDE, uRings[here.ring].z);
    vec2  grows = vec2(swellAt(at + vec2(aside, 0.0)) - swellAt(at - vec2(aside, 0.0)),
                       swellAt(at + vec2(0.0, aside)) - swellAt(at - vec2(0.0, aside))) / (2.0 * aside);
    // it does not grow either way in the middle of a narrow bay, where waves from both sides would meet
    float even  = length(grows);
    coast.out_  = grows / max(even, 1e-3);
    coast.share = coastShare(sea, far);
    coast.rough = roughness(at, swell.z, coast.share);
    coast.open *= smoothstep(CLEAR_WAY_NEEDED.x, CLEAR_WAY_NEEDED.y, even);
    return coast;
}

struct Sea {
    Coast   coast;
    Breaker breaker;
    vec4    strength;    // of each size of wave
    float   windRise;    // metres above the still sea, by the waves of the wind alone
    vec3    shift;       // metres that the water is moved in x, y and z
};

// The water that would be at a place without waves.  rest is relative to the camera.
Sea seaFrom(vec2 rest) {
    Sea   s;
    float far = length(rest), depth = 200.0;
    s.coast = Coast(2600.0, vec2(1.0, 0.0), depth, 0.0, 0.0, -1.0);
    if (length(rest - uMiddle.xy) < GROUND_ENDS) {
        Patch here = patchAt(rest);
        float steep;
        if (here.ring >= 0) {
            depth   = -patchHeight(here, steep);
            s.coast = coastAt(rest, here, depth, far);
        }
    }
    if (depth == 200.0 && uFar.z > 0.0) s.coast.depth = depth = -farHeightAt(rest);
    if (s.coast.rough < 0.0) s.coast.rough = roughness(rest, 0.0, 0.0);
    s.strength = waveStrength(rest, depth, s.coast.rough) * mix(vec4(1.0), mix(OPEN_SEA_LEFT_FLAT, OPEN_SEA_LEFT_ROUGH, s.coast.rough), s.coast.share);

    // Only waves that the grid is fine enough for: smaller ones are in the slopes
    float apart = STEP * sqrt(gridHeight * gridHeight + far * far);
    s.shift = vec3(0.0);
    for (int size = 0; size < 3; size++) {
        float level = log2(apart * float(SIDE) / waveTile(size)) + 0.5;
        if (level > 7.0) continue;
        s.shift += vec3(min(s.strength[size], SIDEWAYS_MOST), s.strength[size], min(s.strength[size], SIDEWAYS_MOST)).xyz * textureLod(waveShifts, vec3(waveAt(rest, size), size), max(level, 0.0)).xyz;
    }
    s.windRise = s.shift.y;
    s.breaker  = breakerAt(rest, s.coast, 1.0 - 0.6 * smoothstep(COARSE.x, COARSE.y, apart), apart);
    float solid = 1.0 - smoothstep(COARSE.z, COARSE.w, apart);
    s.shift.y  += solid * s.breaker.rise;
    s.shift.xz -= solid * s.breaker.forward * s.coast.out_;
    s.shift.y   = min(s.shift.y, mix(ROOM * uCameraPos.y, 100.0, smoothstep(ROOM_OVER.x, ROOM_OVER.y, far)));
    return s;
}