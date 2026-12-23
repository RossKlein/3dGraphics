#version 460 core
#include "common/frame.glsl"

// Many copies of the library's rocks, each half sunk in the ground of its own place.

// ---- Inputs ----------------------------------------------------------

layout(location = 0) in vec3 aPosition;   // metres from the mesh's origin
layout(location = 1) in vec4 aNormal;     // xyz; w is unused
layout(location = 2) in vec4 aSurface;    // tone, crack, open, spare

// One per copy; RockShader describes the words.
struct Instance {
    vec4  posScale;     // camera-relative origin, scale
    uint  turnXY;
    uint  turnZW;
    uint  groundNormal;
    float ground;       // camera-relative height
    uint  soil;
    float fade;
    float size;         // metres across
    float damp;         // of the climate, 0 to 1
};

layout(std430, binding = 0) readonly buffer Instances {
    Instance instances[];
};

// ---- Uniforms --------------------------------------------------------

layout(location = 0) uniform vec3 cameraFromAnchor;   // y: above sea level

// ---- Outputs ---------------------------------------------------------

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;
out vec3  vLocal;       // metres in the mesh's own space, so that detail stays on the rock however it is turned
out vec3  vSurface;     // tone, crack, open
out vec3  vWorld;       // metres from the anchor
out float vDepth;

flat out mat3 vTurn;
flat out vec4 vFoot;        // camera-relative point of the ground under the origin; w: metres across
flat out vec3 vGround;      // normal of that ground
flat out vec4 vSoil;        // colour, amount
flat out vec2 vFadeTint;
flat out float vDamp;

// ---- Main ------------------------------------------------------------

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

    mat3 turn  = rotation(normalize(vec4(unpackSnorm2x16(it.turnXY), unpackSnorm2x16(it.turnZW))));
    vec3 local = aPosition * it.posScale.w;
    vec3 rel   = it.posScale.xyz + turn * local;

    vec4 viewPos = uView * vec4(rel, 1.0);
    gl_Position  = uProjection * viewPos;

    vRelPos  = rel;
    vNormal  = turn * aNormal.xyz;
    vLocal   = local;
    vSurface = aSurface.xyz;
    vWorld   = cameraFromAnchor + rel;
    vDepth   = length(viewPos.xyz);

    vec2 slant = unpackSnorm2x16(it.groundNormal);
    vTurn     = turn;
    vFoot     = vec4(it.posScale.x, it.ground, it.posScale.z, it.size);
    vGround   = vec3(slant.x, sqrt(max(1.0 - dot(slant, slant), 0.01)), slant.y);
    vSoil     = unpackUnorm4x8(it.soil);
    vFadeTint = vec2(it.fade, 0.0);
    vDamp     = it.damp;
}
