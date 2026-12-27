#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/shadow.glsl"
#include "common/rock.glsl"
#include "common/sandstone.glsl"

// Defines supplied by StoneShader:
//   DETAIL_METRES, LARGE_METRES                 metres that the fine and the large textures cover
//   DETAIL_SLOPE, LARGE_SLOPE                   the slope that a full channel of each stands for
//
// A texel is the slope of the height to the right and upward, the tone of the material and the height.

const float TONE      = 0.16;    // the tone channel over its whole range is this much of the colour, so +-8 %
const float BEND      = 0.018;   // metres that the grain moves where the large texture is read, which tears its edges
const vec2  CLOSE     = vec2(2.0, 3.0);   // metres from the camera over which the large slopes give way
const float CLOSE_KEPT = 0.5;
const float SEAM_BAND = 0.12;    // where two projections meet, the band within which both show
const float BY_HEIGHT = 0.3;     // how much the height of a texel says which of them shows
const float ABOVE_SEA = 40.0;    // the gallery stands at y = 0, where rock in a world is wet from the sea

in vec3 vRelPos;
in vec3 vStonePos;
in vec3 vStoneNormal;
flat in mat3 vToWorld;

layout(binding = 0) uniform sampler2DArray stones;

layout(location = 4) uniform ivec3 layers;   // along the beds, across them, large
layout(location = 5) uniform vec2  look;     // 0 for a white stone, 1 for a red one; 1 if the textures may be turned
layout(location = 6) uniform uint  seed;

out vec4 outColor;

float hashed(uint n) {
    n = (n ^ (n >> 16u)) * 2246822519u;
    n = (n ^ (n >> 13u)) * 3266489917u;
    return float((n ^ (n >> 16u)) >> 8u) / 16777216.0;
}

// One of the three flat projections.  p is in metres on it.  Returns in slope the slope of the height over p, in tone
// the tone about 0 and in height 0 to 1.
void project(int axis, int layer, vec2 p, vec2 dpdx, vec2 dpdy, float large,
             out vec2 slope, out float tone, out float height) {
    uint  key    = seed * 1597334677u + uint(axis) * 3812015801u;
    // Each mesh its own place on the textures, mirrored or not, and turned where the stone has no way up.
    vec2  offset = vec2(hashed(key + 1u), hashed(key + 2u)) * LARGE_METRES;
    float angle  = look.y * 6.2831853 * hashed(key + 3u);
    float mirror = hashed(key + 4u) < 0.5 ? -1.0 : 1.0;
    float c = cos(angle), s = sin(angle);
    mat2  m = mat2(c * mirror, s * mirror, -s, c);

    vec2 q  = m * p + offset;
    vec2 dx = m * dpdx, dy = m * dpdy;

    vec4 fine = textureGrad(stones, vec3(q / DETAIL_METRES, layer), dx / DETAIL_METRES, dy / DETAIL_METRES);
    vec2 grain = (fine.rg * (255.0 / 127.5) - 1.0) * DETAIL_SLOPE;
    vec2 bent  = q + BEND * clamp(grain, -1.0, 1.0);
    vec4 big   = textureGrad(stones, vec3(bent / LARGE_METRES, layers.z), dx / LARGE_METRES, dy / LARGE_METRES);
    vec2 broad = (big.rg * (255.0 / 127.5) - 1.0) * LARGE_SLOPE;

    // back from the turned and mirrored texture
    slope  = (grain + large * broad) * m;
    tone   = (fine.b - 0.5) + (big.b - 0.5);
    height = 0.35 * fine.a + 0.65 * big.a;
}

void main() {
    vec3 n     = normalize(vStoneNormal);
    vec3 dpdx  = dFdx(vStonePos), dpdy = dFdy(vStonePos);
    vec3 facet = normalize(cross(dFdx(vRelPos), dFdy(vRelPos)));
    sunReach   = sunShadow(vRelPos, dot(facet, vRelPos) > 0.0 ? -facet : facet);

    float large = mix(CLOSE_KEPT, 1.0, smoothstep(CLOSE.x, CLOSE.y, length(vRelPos)));
    vec3  facing = abs(n);
    float most   = max(facing.x, max(facing.y, facing.z));

    // The surface gradient, in the frame of the beds, of each projection, and how much each is to count.
    vec3  gradient[3] = vec3[](vec3(0.0), vec3(0.0), vec3(0.0));
    vec3  tones  = vec3(0.0);
    vec3  score  = vec3(-1.0);
    for (int axis = 0; axis < 3; axis++) {
        // Too far turned from this one for any height to bring it in.
        if (facing[axis] < most - BY_HEIGHT - SEAM_BAND) continue;
        vec2  slope;
        float tone, height;
        // y of the frame is across the beds: it is up on the faces that cut them
        if (axis == 0) {
            project(axis, layers.y, vStonePos.zy, dpdx.zy, dpdy.zy, large, slope, tone, height);
            gradient[0] = vec3(0.0, slope.y, slope.x);
        } else if (axis == 1) {
            project(axis, layers.x, vStonePos.xz, dpdx.xz, dpdy.xz, large, slope, tone, height);
            gradient[1] = vec3(slope.x, 0.0, slope.y);
        } else {
            project(axis, layers.y, vStonePos.xy, dpdx.xy, dpdy.xy, large, slope, tone, height);
            gradient[2] = vec3(slope.x, slope.y, 0.0);
        }
        tones[axis] = tone;
        score[axis] = facing[axis] + BY_HEIGHT * height;
    }
    // The higher one wins within a narrow band, which gives a ragged edge and not a blur of the two.
    vec3 weight = max(score - (max(score.x, max(score.y, score.z)) - SEAM_BAND), 0.0);
    weight /= weight.x + weight.y + weight.z;

    vec3 slope = weight.x * gradient[0] + weight.y * gradient[1] + weight.z * gradient[2];
    slope -= dot(slope, n) * n;
    vec3 normal = normalize(vToWorld * normalize(n - slope));

    float own    = 2.0 * hashed(seed) - 1.0;
    float tone   = TONE * dot(weight, tones);
    vec3  place  = vRelPos + uCameraPos + vec3(0.0, ABOVE_SEA, 0.0);
    vec3  colour = sandstoneColour(1.0 - look.x, place, smoothstep(0.75, 0.45, abs((vToWorld * n).y)), tone, own, 0.0,
                                   length(vRelPos));
    colour *= 1.0 + tone;

    vec3  lit  = sunAndSky(normal, 1.0) * colour;
    float haze = hazeOver(length(vRelPos));
    outColor = vec4(mix(lit, horizonColor(uTimeOfDay, vRelPos), clamp(haze, 0.0, 1.0)), hideableLight(haze));
}
