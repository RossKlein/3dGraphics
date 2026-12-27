#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"
#include "common/cellnoise.glsl"
#include "common/waves.glsl"
#include "common/breakers.glsl"
#include "common/seaplace.glsl"

// The wash: water that runs over the beach.  It is drawn with the triangles of the ground itself, a little above them, so that however uneven the
// ground is, it never comes through.  Only where the sea does not stand higher anyway: there its own grid shows.  Defines supplied by SeaShader.

layout(location = 1) in ivec3 aSquare;    // xy: world step of the square's first corner, z: its ring

const int GROUND_SIDE = 17;    // points along each side of a square

const vec2  WASH_ABOVE_GROUND = vec2(0.05, 0.0008);    // metres, and more for each metre from the camera
const float BEACH_RISE   = 0.055;                      // metres that an even beach rises with each metre from the shore: what stands higher than that is a bump
const float BUMP_PER_WAVE = 4.0;                       // a wave runs over bumps so many times as high as it is itself above the still sea
const float BUMP_MOST    = 2.5;                        // metres, and none higher than this
const vec2  WASH_STEEP   = vec2(0.22, 0.50);           // rise per metre of the ground over which bumps begin to count in full: rocks stay dry
const vec2  WASH_ENDS    = vec2(650.0, 900.0);         // metres from the camera

out vec3  vRel;         // as in sea/surface.glsl
out vec2  vRest;
out vec4  vStrength;
out float vRise;
out vec4  vCoast;
out vec3  vOut;
out float vCovers;      // metres that the wave reaches higher than the ground counts for, below 0 where it is dry
out float vSeaHigher;   // metres that the sea stands higher than this, above 0 where it is seen instead
out vec3  vFiner;       // xy: the cell of the next finer ring, z: 1 if there is one

void main() {
    int   ring   = aSquare.z;
    ivec2 cell   = clamp(aSquare.xy + ivec2(gl_VertexID / GROUND_SIDE, gl_VertexID % GROUND_SIDE) - uRingOrigins[ring].xy, 0, NQ);
    vec2  at     = ringPosition(ring, cell);
    float ground = drawnHeight(ring, cell), far = length(at);

    // which water has been moved here
    Sea sea = seaFrom(at);
    vRest   = at;
    for (int i = 0; i < 2; i++) {
        vRest = at - sea.shift.xz;
        sea   = seaFrom(vRest);
    }
    vStrength = sea.strength;
    vCoast    = vec4(sea.coast.sea, sea.coast.depth, sea.coast.share, sea.coast.open);
    vOut      = vec3(sea.coast.out_, sea.coast.rough);
    vRise     = sea.windRise;

    // How far up it runs goes by the way to the shore, not by each bump
    float level  = sea.shift.y;
    float even   = BEACH_RISE * texelFetch(groundHeight, ringTexel(ring, cell), 0).b;
    float counts = max(min(ground, even), ground - min(BUMP_PER_WAVE * max(sea.breaker.rise, 0.0), BUMP_MOST));
    vec2  rises  = vec2(fetchHeight(ring, cell + ivec2(1, 0)) - fetchHeight(ring, cell - ivec2(1, 0)),
                        fetchHeight(ring, cell + ivec2(0, 1)) - fetchHeight(ring, cell - ivec2(0, 1))) / (2.0 * uRings[ring].z);
    counts  = mix(counts, ground, smoothstep(WASH_STEEP.x, WASH_STEEP.y, length(rises)));
    vCovers = mix(level - counts, -0.5, smoothstep(WASH_ENDS.x, WASH_ENDS.y, far));

    float height = ground + WASH_ABOVE_GROUND.x + WASH_ABOVE_GROUND.y * far;
    vSeaHigher   = level - height;
    vFiner       = ring == 0 ? vec3(0.0) : vec3((at - uRings[ring - 1].xy) / uRings[ring - 1].z + float(NV / 2), 1.0);
    vRel         = vec3(at.x, height - uCameraPos.y, at.y);
    gl_Position  = uProjection * (uView * vec4(vRel, 1.0));
}
