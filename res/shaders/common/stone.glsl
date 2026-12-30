// The textures of a world's stones, for its rocks and for the bare ground between them.
// Needs common/frame.glsl.  Defines supplied from Java:
//   DETAIL_METRES, LARGE_METRES     metres that the fine and the large textures cover
//   DETAIL_SLOPE, LARGE_SLOPE       the slope that a full channel of each stands for
//
// A texel is the slope of the height to the right and upward, the tone of the material and the height.  Each stone has
// a fine texture for faces along its beds, one for faces that cut them, and a large one over both.

layout(binding = 3) uniform sampler2DArray stoneTextures;

layout(std140, binding = 4) uniform Stones {
    ivec4 uStones[8];   // by slot: layers of the fine, the fine across the beds and the large; w: 1 if it has a way up
};

const float STONE_SHADE  = 0.16;    // the tone channel over its whole range is this much of the colour, so +-8 %
const float STONE_RELIEF = 1.45;    // times steeper than the large texture has it, or its shape is lost some way off
const float STONE_BEND   = 0.018;   // metres that the grain moves where the large texture is read, which tears its edges
const vec2  STONE_CLOSE  = vec2(2.0, 3.0);   // metres from the camera over which the large slopes give way
const float STONE_KEPT   = 0.5;
const float STONE_SEAM   = 0.12;    // where two projections meet, the band within which both show
const float STONE_HEIGHT = 0.3;     // how much the height of a texel says which of them shows

// Blocks of the ground, metres, each with its own place on the textures: their borders look like joints, and the
// repeats of the large texture do not line up over a whole face.
const vec3  STONE_BLOCK  = vec3(37.0, 23.0, 37.0);

float stoneHash(uint n) {
    n = (n ^ (n >> 16u)) * 2246822519u;
    n = (n ^ (n >> 13u)) * 3266489917u;
    return float((n ^ (n >> 16u)) >> 8u) / 16777216.0;
}

// One of the three flat projections.  p is in metres on it, xy for the fine texture and zw for the large one, which
// differ by whole repeats at most.  Returns the slope of the height over p, the tone about 0, and the height 0 to 1.
vec4 stoneFace(ivec4 stone, int layer, uint key, bool turned, vec4 p, vec2 dpdx, vec2 dpdy, float large) {
    vec2  offset = vec2(stoneHash(key + 1u), stoneHash(key + 2u)) * LARGE_METRES;
    float angle  = turned ? 6.2831853 * stoneHash(key + 3u) : 0.0;
    float mirror = stoneHash(key + 4u) < 0.5 ? -1.0 : 1.0;
    float c = cos(angle), s = sin(angle);
    mat2  m = mat2(c * mirror, s * mirror, -s, c);

    vec2 dx = m * dpdx, dy = m * dpdy;
    vec4 fine  = textureGrad(stoneTextures, vec3((m * p.xy + offset) / DETAIL_METRES, layer),
                             dx / DETAIL_METRES, dy / DETAIL_METRES);
    vec2 grain = (fine.rg * (255.0 / 127.5) - 1.0) * DETAIL_SLOPE;
    vec2 bent  = m * p.zw + offset + STONE_BEND * clamp(grain, -1.0, 1.0);
    vec4 big   = textureGrad(stoneTextures, vec3(bent / LARGE_METRES, stone.z), dx / LARGE_METRES, dy / LARGE_METRES);
    vec2 broad = (big.rg * (255.0 / 127.5) - 1.0) * LARGE_SLOPE;

    // back from the turned and mirrored texture
    return vec4((grain + large * broad) * m, fine.b + big.b - 1.0, 0.35 * fine.a + 0.65 * big.a);
}

// The surface of a stone: in xyz the gradient of its height in the space of the pattern, not yet laid into the surface,
// and in w by how much of it the colour is lighter or darker.
//
// fine, large  the point in metres, y across the beds; they may differ by whole repeats of their textures
// n            normal of the surface there
// away         metres from the camera
// stone        its layers, as in uStones
vec4 stoneSurface(ivec4 stone, uint seed, bool free, vec3 fine, vec3 large, vec3 n, vec3 dpdx, vec3 dpdy, float away) {
    if (stone.z < 0) return vec4(0.0);      // not there yet
    bool  turned  = free && (stone.w & 1) == 0;
    float strong  = mix(STONE_KEPT, STONE_RELIEF, smoothstep(STONE_CLOSE.x, STONE_CLOSE.y, away));
    vec3  facing  = abs(n);
    float least   = max(facing.x, max(facing.y, facing.z)) - STONE_HEIGHT - STONE_SEAM;
    uint  key     = seed * 1597334677u;

    vec4 x = vec4(0.0), y = vec4(0.0), z = vec4(0.0);
    vec3 score = vec3(-1.0);
    // y is up on the faces that cut the beds
    if (facing.x >= least) {
        x = stoneFace(stone, stone.y, key, turned, vec4(fine.zy, large.zy), dpdx.zy, dpdy.zy, strong);
        score.x = facing.x + STONE_HEIGHT * x.w;
    }
    if (facing.y >= least) {
        y = stoneFace(stone, stone.x, key + 3812015801u, turned, vec4(fine.xz, large.xz), dpdx.xz, dpdy.xz, strong);
        score.y = facing.y + STONE_HEIGHT * y.w;
    }
    if (facing.z >= least) {
        z = stoneFace(stone, stone.y, key + 3329064306u, turned, vec4(fine.xy, large.xy), dpdx.xy, dpdy.xy, strong);
        score.z = facing.z + STONE_HEIGHT * z.w;
    }
    // The higher one wins within a narrow band, which gives a ragged edge and not a blur of the two.
    vec3 weight = max(score - (max(score.x, max(score.y, score.z)) - STONE_SEAM), 0.0);
    weight /= weight.x + weight.y + weight.z;

    return vec4(weight.x * vec3(0.0, x.y, x.x) + weight.y * vec3(y.x, 0.0, y.y) + weight.z * vec3(z.xy, 0.0),
                STONE_SHADE * dot(weight, vec3(x.z, y.z, z.z)));
}

vec4 stoneSurface(int slot, uint seed, bool free, vec3 fine, vec3 large, vec3 n, vec3 dpdx, vec3 dpdy, float away) {
    return stoneSurface(uStones[slot], seed, free, fine, large, n, dpdx, dpdy, away);
}

// The same for the ground, and for the plates that are a skin of it: laid out in the world, its beds level, so that it
// runs on from one into the other.  rel is relative to the camera, in world axes.
vec4 groundStone(int slot, vec3 rel, vec3 n, vec3 dpdx, vec3 dpdy) {
    vec3  world = rel + uCameraPos;
    ivec3 block = ivec3(floor((world + 4.0 * sin(world.yzx / vec3(11.0, 9.0, 13.0))) / STONE_BLOCK));
    uint  seed  = uint(block.x) * 2654435761u ^ uint(block.y) * 3266489917u ^ uint(block.z) * 668265263u;
    // The camera's place within one repeat, as a position far out is too coarse for a texel.
    return stoneSurface(slot, seed, false, rel + mod(uCameraPos, DETAIL_METRES), rel + mod(uCameraPos, LARGE_METRES),
                        n, dpdx, dpdy, length(rel));
}
