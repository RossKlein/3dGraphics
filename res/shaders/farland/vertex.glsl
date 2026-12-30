#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"
#include "common/farland.glsl"

// The land beyond the rings: a frame around them, a frame of twice the size around that, and so on.  Each reaches one cell under what it
// goes around, where its edge is bent down so that no gap shows.  Defines supplied by FarLandShader: SIDE, HOLE_FROM, HOLE_TO, SPACING.

uniform vec2  middle;     // of the frame, from the camera
uniform ivec2 texel;      // of the map there
uniform int   every;      // texels from one point of the frame to the next

out vec3 vRelPos;    // camera-relative, world axes

const float BENT = 0.5;    // of a cell, how far down

void main() {
    ivec2 cell   = ivec2(gl_VertexID / (SIDE + 1), gl_VertexID % (SIDE + 1)) - SIDE / 2;
    ivec2 at     = texel + cell * every;
    ivec2 size   = textureSize(farHeight, 0);
    float wide   = float(every) * SPACING;
    float height = all(greaterThanEqual(at, ivec2(0))) && all(lessThan(at, size)) ? texelFetch(farHeight, at, 0).r : -200.0;
    bool  inner  = all(greaterThanEqual(cell, ivec2(HOLE_FROM))) && all(lessThanEqual(cell, ivec2(HOLE_TO)));
    if (inner) height -= BENT * wide;
    vec2 rel    = middle + vec2(cell) * wide;
    vRelPos     = vec3(rel.x, height - uCameraPos.y, rel.y);
    gl_Position = uProjection * (uView * vec4(vRelPos, 1.0));
}
