#version 460 core
// What a layer of the shadow map begins with: for every piece of it, see marks.glsl, the depth of what is furthest from the sun of all that
// needs a shadow there, and 0 where nothing does.  Whatever is drawn behind that casts on nothing that is looked at, and the graphics card
// can drop its pixels before their shader runs.  A piece is one point as large as that.  Defines supplied by ShadowFillShader: PIECE.

layout(binding = 0) uniform sampler2DArray needed;     // see widen.glsl

layout(location = 0) uniform ivec3 uLayer;             // which one, how many pieces along a side are drawn, and its texels
layout(location = 1) uniform float uSlack;             // added to the depth, as the air and the surface of water are marked by few lines of sight

void main() {
    ivec2 piece = ivec2(gl_VertexID % uLayer.y, gl_VertexID / uLayer.y);
    float depth = texelFetch(needed, ivec3(piece, uLayer.x), 0).r;
    if (depth > 0.0) depth = min(depth + uSlack, 1.0);
    gl_PointSize = float(PIECE);
    gl_Position  = vec4((vec2(piece) + 0.5) * float(2 * PIECE) / float(uLayer.z) - 1.0, 2.0 * depth - 1.0, 1.0);
}