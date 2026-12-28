#version 460 core
// How far one can see in each piece of the picture, for test.glsl: the furthest depth in it, in ever larger pieces.
// Defines supplied by HidingShader: GROUP, TILE; FROM_PICTURE for the finest level, which is made from the picture itself.

layout(local_size_x = GROUP, local_size_y = GROUP) in;

layout(binding = 0) uniform sampler2D from;     // the depth of the picture, or this very texture, of which the level before is read
layout(r32f, binding = 0) uniform writeonly image2D to;

layout(location = 0) uniform int level;         // that is made

void main() {
    ivec2 at = ivec2(gl_GlobalInvocationID.xy);
    if (any(greaterThanEqual(at, imageSize(to)))) return;
    float furthest = 0.0;
#ifdef FROM_PICTURE
    ivec2 size = textureSize(from, 0);
    // Pieces that lie wholly beside the picture hide nothing and show nothing
    if (all(lessThan(at * TILE, size))) {
        for (int y = 1; y < TILE; y += 2) {
            for (int x = 1; x < TILE; x += 2) {
                vec4 four = textureGather(from, vec2(at * TILE + ivec2(x, y)) / vec2(size));
                furthest  = max(furthest, max(max(four.x, four.y), max(four.z, four.w)));
            }
        }
    }
#else
    for (int k = 0; k < 4; k++) furthest = max(furthest, texelFetch(from, 2 * at + ivec2(k & 1, k >> 1), level - 1).r);
#endif
    imageStore(to, at, vec4(furthest));
}