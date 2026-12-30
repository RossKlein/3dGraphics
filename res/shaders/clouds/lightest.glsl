#version 460 core

// The most sun that gets through anywhere in each block of the map of shade, for the processor to read.
// Defines supplied by CloudShader: BLOCK, texels along a side of one.

layout(local_size_x = 8, local_size_y = 8) in;
layout(binding = 0) uniform sampler2D shades;
layout(binding = 0, r8) writeonly uniform image2D lightest;

void main() {
    ivec2 to = ivec2(gl_GlobalInvocationID.xy);
    float most = 0.0;
    for (int i = 0; i < BLOCK * BLOCK; i++) most = max(most, texelFetch(shades, to * BLOCK + ivec2(i % BLOCK, i / BLOCK), 0).r);
    imageStore(lightest, to, vec4(most));
}
