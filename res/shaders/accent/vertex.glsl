#version 460 core
#include "common/frame.glsl"
#include "common/wind.glsl"

// Bushes, moss, dead wood and the like, see AccentMesh for what a vertex holds.  With COPIES many at once; with CASTING, for
// the shadows of those that dissolve or change their level.

layout(location = 0) in vec3 aPosition;   // metres from its foot
layout(location = 1) in vec4 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aColour;     // and how open to the sky
layout(location = 4) in vec4 aMore;       // kind and layer of its skin, moss and roughness, 0 to 255 each

const float LEAVES = 1.0;                 // the kind PICTURE

#ifdef COPIES
#include "common/unpack.glsl"

const float LEVELS_APART = 0.012;   // metres, for each metre from the camera, that two levels of detail differ by

// One per copy; AccentShader describes the words.
struct Instance {
    float x, y, z;
    float size;
    uint  turnXY, turnZW;
    uint  dampTone;
    uint  share;
};

layout(std430, binding = 0) readonly buffer Instances {
    Instance instances[];
};

flat out float vDamp;
flat out float vTone;
flat out vec2  vShare;

mat3 rotation(vec4 q) {
    vec3 a = q.xyz * q.xyz * 2.0;
    vec3 b = q.xyz * q.yzx * 2.0;     // xy, yz, zx
    vec3 c = q.xyz * q.w * 2.0;
    return mat3(1.0 - a.y - a.z, b.x + c.z,       b.z - c.y,
                b.x - c.z,       1.0 - a.x - a.z, b.y + c.x,
                b.z + c.y,       b.y - c.x,       1.0 - a.x - a.y);
}
#else
layout(location = 0) uniform vec4 place;  // camera-relative position of its foot, times its size
layout(location = 1) uniform vec2 turn;   // cosine and sine
#endif

// All is drawn twice, first its depth alone: that has to come out the same.
invariant gl_Position;

out vec3 vRelPos;     // camera-relative, world axes
out vec3 vAt;         // from its foot, not turned
out vec3 vNormal;
out vec2 vUv;
out vec4 vColour;
out vec2 vMore;
flat out ivec2 vSkin;

void main() {
#ifdef COPIES
    Instance it = instances[gl_BaseInstance + gl_InstanceID];
    mat3 turned = rotation(normalize(vec4(unpackSnorm2x16(it.turnXY), unpackSnorm2x16(it.turnZW))));
    vec3 rel    = vec3(it.x, it.y, it.z) + it.size * (turned * aPosition);
    vec2 own    = unpackSnorm2x16(it.dampTone);
    vDamp       = own.x;
    vTone       = own.y;
    vShare      = unpackUnorm2x16(it.share);
#ifdef CASTING
    rel -= uSunDir * (vShare.x * LEVELS_APART * length(rel));
    vShare.x = 0.0;
#endif
    vNormal     = turned * aNormal.xyz;
#else
    mat2 level  = mat2(turn.x, turn.y, -turn.y, turn.x);
    vec3 rel    = place.xyz + place.w * vec3(level * aPosition.xz, aPosition.y).xzy;
    vNormal     = vec3(level * aNormal.xz, aNormal.y).xzy;
#endif
    // Leaves only: logs lie still, and twigs are too short for the difference to show.
    if (aMore.x == LEAVES) {
        float up = max(aPosition.y, 0.0);
        rel.xz  += uWind.xy * (uWind.z * 0.03 * up * (0.3 + gustAt(rel.xz + uCameraPos.xz) + 0.25 * sin(2.3 * uAirSeconds + dot(rel.xz + uCameraPos.xz, vec2(0.9, 1.3)))));
        rel     += 0.6 * min(up, 1.0) * flutter(aPosition);
    }
    gl_Position = uProjection * (uView * vec4(rel, 1.0));
    vRelPos     = rel;
    vAt         = aPosition;
    vUv         = aUv;
    vColour     = aColour;
    vMore       = aMore.zw / 255.0;
    vSkin       = ivec2(aMore.xy + 0.5);
}
