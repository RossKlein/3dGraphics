// Rock is dark where the sea wets it: a narrow band on a calm coast, and far up the walls where the waves are rough.
// Needs common/frame.glsl, common/rock.glsl and common/ground.glsl.
#include "common/roughsea.glsl"

// Metres above the sea up to which rock is wet, and from which it is dry: where the waves are calmest, and where they are roughest.
const vec2  WET_CALM      = vec2(0.3, 1.2);
const vec2  WET_ROUGH     = vec2(4.0, 11.0);
const float WET_SHELTERED = 0.25;                      // how much of the roughness is left where no open water lies before the shore
const vec2  WET_OPEN      = vec2(0.30, 0.75);          // share of open water from which waves come in, and in full, as OPEN_WATER_NEEDED
const float WET_UNEVEN    = 0.9;                       // how far its edge goes up and down, as a share of its height; 0 is a level line
const vec3  ROCK_WET      = vec3(0.536, 0.504, 0.48);  // times the colour where it is

layout(binding = 11) uniform sampler2DArray groundSwell;    // y: how much open water the waves come over, z: how much rougher high land makes the sea

// Times the colour of rock.  cell is the point in the cells of the ring, which is below 0 for none; rel is the point from the
// camera and world the same in metres, y above sea level.
vec3 rockWet(int ring, vec2 cell, vec3 rel, vec3 world) {
    if (world.y > WET_ROUGH.y * (1.0 + 0.5 * WET_UNEVEN)) return vec3(1.0);
    float rough = 0.0;
    if (ring >= 0) {
        vec2  low  = clamp(floor(cell), vec2(0.0), vec2(NQ - 1)), f = clamp(cell - low, 0.0, 1.0);
        ivec2 step = (uRingOrigins[ring].xy + ivec2(low)) & (NV - 1);
        vec3  here = vec3(vec2(step + 1) / float(NV), ring);
        vec4  w    = vec4((1.0 - f.x) * f.y, f.x * f.y, f.x * (1.0 - f.y), (1.0 - f.x) * (1.0 - f.y));
        float land = dot(textureGather(groundSwell, here, 2), w), open = dot(textureGather(groundSwell, here, 1), w);
        rough = roughness(rel.xz, land, 1.0) * mix(WET_SHELTERED, 1.0, smoothstep(WET_OPEN.x, WET_OPEN.y, open));
    }
    // Uneven, and drawn out downwards, as water runs off
    float uneven = 0.65 * rockNoiseAt(world * vec3(0.11, 0.03, 0.11) + 210.0, ivec3(0)) + 0.35 * rockNoiseAt(world * vec3(0.47, 0.09, 0.47) + 250.0, ivec3(0));
    vec2  reach  = mix(WET_CALM, WET_ROUGH, rough) * (1.0 + WET_UNEVEN * (uneven - 0.5));
    return mix(ROCK_WET, vec3(1.0), smoothstep(reach.x, reach.y, world.y));
}
