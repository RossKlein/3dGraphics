#version 460 core
// Makes the marks of marks.glsl ready for hiding/test.glsl: at first each piece takes over what is deepest of it and those around it, as shadows
// are blurred over some texels; then ever larger pieces.  Defines supplied by ShadowMarkShader: GROUP; FINEST for the first of these.

layout(local_size_x = GROUP, local_size_y = GROUP) in;

#ifdef FINEST
layout(r32ui, binding = 3) uniform readonly uimage2DArray shadowMarks;
#else
layout(binding = 0) uniform sampler2DArray from;    // this very texture, of which the level before is read
#endif
layout(r32f, binding = 0) uniform writeonly image2DArray to;

layout(location = 0) uniform int level;    // that is made

void main() {
    ivec3 at = ivec3(gl_GlobalInvocationID);
    if (any(greaterThanEqual(at.xy, imageSize(to).xy))) return;
#ifdef FINEST
    uint deepest = 0u;
    // beside the picture there is 0
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) deepest = max(deepest, imageLoad(shadowMarks, at + ivec3(x, y, 0)).r);
    imageStore(to, at, vec4(uintBitsToFloat(deepest)));
#else
    float deepest = 0.0;
    for (int k = 0; k < 4; k++) deepest = max(deepest, texelFetch(from, ivec3(2 * at.xy + ivec2(k & 1, k >> 1), at.z), level - 1).r);
    imageStore(to, at, vec4(deepest));
#endif
}