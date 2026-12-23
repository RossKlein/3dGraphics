#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"

// Many copies of the library's rocks, each half sunk in the ground of its own place.  Where one meets the ground its
// foot flows into it; everything higher up keeps the shape it was made with.

// Defines supplied by RockShader:
//   LOD_COUNT, RING_VERTS

// ---- Strength --------------------------------------------------------

const float BAND      = 0.2;    // of a rock's size: how high above the ground it flows into it
const float BAND_MOST = 8.0;    // metres
const float SPREAD    = 0.4;    // of the band: how far out the foot of a face runs
const float SETTLE    = 0.6;    // how far what hardly stands out is drawn down to the ground, 0 to 1

// ---- Inputs ----------------------------------------------------------

layout(location = 0) in vec3 aPosition;   // metres from the mesh's origin
layout(location = 1) in vec4 aNormal;     // xyz; w is unused
layout(location = 2) in vec4 aSurface;    // tone, crack, open, spare

// One per copy; RockShader describes the words.
struct Instance {
    float x, y, z;      // camera-relative origin
    float scale;
    uint  turnXY;
    uint  turnZW;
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

out float vAbove;       // metres over the ground, very many where there is none to be had
out float vMoved;       // 0 to 1: how far the surface has left the shape that its normals are of

flat out mat3 vTurn;
flat out float vSize;       // metres across, 0 for no ground
flat out float vBand;       // metres above the ground in which rock and ground run into each other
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

// Lets the foot of a rock down into the ground and out over it.  All of it follows from where a vertex is and never
// from its normal, so that the copies of a vertex along a crease stay together and no crack opens.
vec3 flowed(vec3 rel, vec3 middle, float size, float band, float soil, inout float above, out float moved) {
    moved = 0.0;
    Patch here = patchAt(rel.xz);
    if (here.ring < 0) return rel;
    float steep;
    float under = patchHeight(here, steep);
    above = rel.y + uCameraPos.y - under;
    // What is deep in the ground is left alone too: it would only tilt the faces that reach up out of it.
    if (above >= band || above <= -2.0 * band) return rel;

    float soft = yielding(under, patchColour(here), soil);
    if (soft <= 0.0) return rel;
    // Stones have nothing to spare: pressed to the ground only scraps of them would be left.
    float broad = smoothstep(1.5, 6.0, size);
    soft *= broad;
    float low  = 1.0 - clamp(above / band, 0.0, 1.0);
    // On a steep face a foot run out would hang from it in points.
    float push = SPREAD * band * low * low * smoothstep(-2.0, -0.5, above / band) * soft
               * (1.0 - 0.85 * smoothstep(0.6, 1.4, steep));
    // Away from the rock's middle, which all copies of a vertex agree on and which is outwards for a face.
    vec2  away = rel.xz - middle.xz;
    away /= max(length(away), 0.25 * size);
    rel.xz += away * push;
    Patch there = patchAt(rel.xz);
    float drop  = there.ring < 0 ? 0.0 : patchHeight(there, steep) - under;
    // Where the ground falls away or climbs within the run-out, less of it: a foot that cannot follow the ground
    // would stand off it as a flap, and one that did would hang down a drop or climb a wall.
    float kept  = 1.0 - smoothstep(0.25 * band, band, abs(drop));
    rel.xz -= away * push * (1.0 - kept);

    // What hardly stands out settles; the profile leaves the band with the slope it had, so no edge shows there.
    if (above > 0.0) {
        float s = above / band;
        above = mix(above, band * s * s * (2.0 - s), SETTLE * soft);
    }
    // The ground where the vertex ends up is all but this far along the slope to where it was looked up.
    rel.y = under + drop * kept + above - uCameraPos.y;
    moved = soft * low;
    return rel;
}

void main() {
    Instance it = instances[gl_BaseInstance + gl_InstanceID];

    mat3 turn  = rotation(normalize(vec4(unpackSnorm2x16(it.turnXY), unpackSnorm2x16(it.turnZW))));
    vec3 local  = aPosition * it.scale;
    vec3 origin = vec3(it.x, it.y, it.z);
    vec4 soil   = unpackUnorm4x8(it.soil);
    float band  = min(BAND * it.size, BAND_MOST);
    float above = 1e9;
    float moved;
    vec3 rel    = flowed(origin + turn * local, origin + turn * vec3(0.0, 0.4 * it.size, 0.0),
                         it.size, band, soil.a, above, moved);

    vec4 viewPos = uView * vec4(rel, 1.0);
    gl_Position  = uProjection * viewPos;

    vRelPos  = rel;
    vNormal  = turn * aNormal.xyz;
    vLocal   = local;
    vSurface = aSurface.xyz;
    vWorld   = cameraFromAnchor + rel;
    vDepth   = length(viewPos.xyz);

    vAbove    = above;
    vMoved    = moved;
    vTurn     = turn;
    vSize     = it.size;
    vBand     = band;
    vSoil     = soil;
    vFadeTint = vec2(it.fade, 0.0);
    vDamp     = it.damp;
}
