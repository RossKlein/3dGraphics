#version 460 core
#include "common/frame.glsl"
#include "common/unpack.glsl"

// Many copies of the corals, each standing on the sea floor or on another.  With CASTING, for the shadows of those that
// dissolve or change their level.

const float LEVELS_APART = 0.006;   // metres, for each metre from the camera, that two levels of detail differ by

layout(location = 0) in vec3 aPosition;   // units of the shape from its foot
layout(location = 1) in vec4 aPacked;     // normal, and how open it is there
layout(location = 2) in vec4 aTip;        // x: 0 where it began to grow to 1 at its tips and rims

// One per copy; CoralShader describes the words.
struct Instance {
    float x, y, z;
    float unit;
    uint  turnXY, turnZW;
    uint  body, tips;
    uint  share;
};

layout(std430, binding = 0) readonly buffer Instances {
    Instance instances[];
};

// All is drawn twice, first its depth alone: that has to come out the same.
invariant gl_Position;

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;
out vec3  vLocal;       // metres in the coral's own space
out vec3  vOwnNormal;   // the normal there
out float vOpen;
out float vTip;

flat out mat3  vTurn;
flat out vec3  vBody, vTips;
flat out int   vSkin;
flat out float vOwn;    // 0 to 1, its own number
flat out float vUnit;
flat out vec2  vShare;

mat3 rotation(vec4 q) {
    vec3 a = q.xyz * q.xyz * 2.0;
    vec3 b = q.xyz * q.yzx * 2.0;     // xy, yz, zx
    vec3 c = q.xyz * q.w * 2.0;
    return mat3(1.0 - a.y - a.z, b.x + c.z,       b.z - c.y,
                b.x - c.z,       1.0 - a.x - a.z, b.y + c.x,
                b.z + c.y,       b.y - c.x,       1.0 - a.x - a.y);
}

void main() {
    Instance it = instances[gl_BaseInstance + gl_InstanceID];
    vTurn      = rotation(normalize(vec4(unpackSnorm2x16(it.turnXY), unpackSnorm2x16(it.turnZW))));
    vLocal     = aPosition * it.unit;
    vOwnNormal = unpackNormal(aPacked);
    vNormal    = vTurn * vOwnNormal;
    vec3 rel   = vec3(it.x, it.y, it.z) + vTurn * vLocal;
    vShare     = unpackUnorm2x16(it.share);
#ifdef CASTING
    rel -= uSunDir * (vShare.x * LEVELS_APART * length(rel));
    vShare.x = 0.0;
#endif
    vRelPos     = rel;
    vOpen       = clamp(aPacked.z, 0.0, 1.0);
    vTip        = clamp(aTip.x, 0.0, 1.0);
    vec4 body   = unpackUnorm4x8(it.body), tips = unpackUnorm4x8(it.tips);
    vBody       = body.rgb;
    vTips       = tips.rgb;
    vSkin       = int(it.body >> 24u);
    vOwn        = tips.a;
    vUnit       = it.unit;
    gl_Position = uProjection * (uView * vec4(rel, 1.0));
}
