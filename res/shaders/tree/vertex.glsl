#version 460 core
#include "common/frame.glsl"
#include "common/wind.glsl"

// Wood and leaves alike, see TreeMesh for what a vertex holds.
// Defines supplied by TreeShader: COPIES for trees that are copies of a shape, each with a record; LEAVES for leaves; PICKED for
// copies of which only some are drawn, whose numbers are in a list, see hiding/test.glsl; NUMBERED to pass that number on.

layout(location = 0) in vec3 aPosition;   // metres from the mesh's origin
layout(location = 1) in vec4 aNormal;     // w: 1 for what is on a trunk that leans, see TreeMesh.stiffen
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec3 aMore;

#ifdef COPIES
struct Tree {
    vec4 place;    // camera-relative position of its foot, times its height
    vec4 turn;     // cosine and sine of its turn, both times its width; tone of its leaves; 1 and more: in 16 bits a
                   // number of its own, above them the layer of its bark
    vec4 share;    // xy: from and to which threshold of the dither it has the pixels; zw: how the ground rises along x and z
    vec4 lean;     // xy: metres over along x and z to a metre of height; z: how far its foot stands out from the slope;
                   // w: metres up over which it then turns upwards
};
layout(std430, binding = 0) readonly buffer Trees { Tree trees[]; };
#ifdef PICKED
layout(std430, binding = 1) readonly buffer Seen { uint seen[]; };
#endif
#ifdef NUMBERED
flat out int vNumber;
#endif

flat out vec4 crown;    // as leaf.glsl has it
flat out vec3 vTone;    // what the leaves' colour is multiplied with
flat out int  vBark;

const float CROWN = 38.0;    // metres up to about the middle of a crown
const float ROOTS = 9.0;     // and up to which a tree leans on the slope that it stands on
#else
layout(location = 0) uniform vec3 origin;    // camera-relative position of the mesh's origin
layout(location = 4) uniform vec2 share;     // from and to which threshold of the dither it has the pixels
#endif

const float FULL_REACH = 64.0;    // metres, as TreeMesh.REACH

// Two shaders have to put a leaf at the very same depth, see leaf.glsl.
invariant gl_Position;

out vec3 vRelPos;     // camera-relative, world axes
out vec3 vNormal;
out vec2 vUv;
out vec3 vMore;
flat out vec2 vShare;
out vec3 vInTree;      // metres from its foot, without the wind
flat out int vOwn;     // a number of the tree's own

void main() {
#ifdef COPIES
#ifdef PICKED
    Tree tree   = trees[seen[gl_BaseInstance + gl_InstanceID]];
#else
    Tree tree   = trees[gl_BaseInstance + gl_InstanceID];
#endif
#ifdef NUMBERED
    vNumber     = int(seen[gl_BaseInstance + gl_InstanceID]);
#endif
    int  kind   = int(tree.turn.w) - 1;
    vec2 turn   = tree.turn.xy;
    mat2 level  = mat2(turn.x, -turn.y, turn.y, turn.x);
    vec3 rel    = tree.place.xyz + vec3(0.0, aPosition.y * tree.place.w, 0.0);
    vec2 away   = level * aPosition.xz;
    rel.xz     += away;
    rel.y      += dot(tree.share.zw, away) * (1.0 - smoothstep(0.0, ROOTS, aPosition.y));
    vec3 normal = vec3(0.0, aNormal.y / tree.place.w, 0.0);
    normal.xz   = level * aNormal.xz / dot(turn, turn);
    // The whole tree is shifted sideways, further the higher up: evenly by its lean, and downhill where the trunk
    // comes out of a slope before it turns upwards.
    float up    = max(aPosition.y * tree.place.w, 0.0), high = CROWN * tree.place.w;
    vec2  out_  = -tree.share.zw * tree.lean.z;
    float still = exp(-up / tree.lean.w);
    rel.xz     += tree.lean.xy * up + out_ * tree.lean.w * (1.0 - still);
    normal.y   -= dot(tree.lean.xy + out_ * still, normal.xz);
    vec2  over  = tree.lean.xy * high + out_ * tree.lean.w * (1.0 - exp(-high / tree.lean.w));
    crown       = vec4(tree.place.xyz + vec3(over.x, high, over.y), float((kind & 0xFFFF) + 1));
    float own   = float(kind & 255) / 255.0;
    vec2  foot  = tree.place.xz + uCameraPos.xz;
    rel.xz     += treeSway(foot, up, own);
    crown.xz   += treeSway(foot, high, own);
    vBark       = kind >> 16;
    vTone       = vec3(1.0);
    vec2 share  = tree.share.xy;
#else
    vec3 rel    = origin + aPosition;
    vec3 normal = aNormal.xyz;
    float own   = 0.0;
    vec2  foot  = origin.xz + uCameraPos.xz;
    rel.xz     += treeSway(foot, max(aPosition.y, 0.0), own);
#endif
#ifdef LEAVES
    float reach = aNormal.w < 0.5 ? branchReach(aPosition) : FULL_REACH * fract(aMore.x);
#else
    float reach = aNormal.w < 0.5 ? branchReach(aPosition) : 0.0;
#endif
    rel        += branchSway(foot, aPosition, reach, own);
#ifdef LEAVES
    rel        += flutter(aPosition);
#endif
#ifdef COPIES
    vOwn        = kind & 0xFFFF;
#else
    vOwn        = 0;
#endif
    vInTree     = aPosition;
    gl_Position = uProjection * (uView * vec4(rel, 1.0));
    vRelPos     = rel;
    vNormal     = normal;
    vUv         = aUv;
    vMore       = aMore;
#if defined(COPIES) && defined(LEAVES)
    vTone = 2.0 * unpackUnorm4x8(floatBitsToUint(tree.turn.z)).rgb;
#endif
    vShare      = share;
}