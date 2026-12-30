#version 460 core

// Adds up all waves of a line at once: a fast Fourier transform of SIDE points, for four complex numbers together.
// Run over all rows and then over all columns.  Defines supplied by WaveShader: SIDE and STAGES, its logarithm.

layout(local_size_x = SIDE / 2) in;    // one to each pair

layout(binding = 0, rgba32f) uniform image2DArray one;
layout(binding = 1, rgba32f) uniform image2DArray two;

layout(location = 0) uniform int upward;    // 0 for rows, 1 for columns

shared vec4 a[SIDE], b[SIDE];

ivec3 place(int i) {
    int line = int(gl_WorkGroupID.x);
    return ivec3(upward == 1 ? ivec2(line, i) : ivec2(i, line), gl_WorkGroupID.y);
}

vec4 turned(vec2 by, vec4 v) {
    return vec4(by.x * v.x - by.y * v.y, by.x * v.y + by.y * v.x, by.x * v.z - by.y * v.w, by.x * v.w + by.y * v.z);
}

void main() {
    int own = int(gl_LocalInvocationID.x);
    for (int i = 2 * own; i < 2 * own + 2; i++) {
        ivec3 from = place(int(bitfieldReverse(uint(i)) >> (32 - STAGES)));
        a[i] = imageLoad(one, from);
        b[i] = imageLoad(two, from);
    }
    for (int stage = 0; stage < STAGES; stage++) {
        memoryBarrierShared();
        barrier();
        int   half_ = 1 << stage, in_ = own & (half_ - 1);
        int   top   = ((own - in_) << 1) + in_, low = top + half_;
        float angle = 3.14159265 * float(in_) / float(half_);
        vec2  by    = vec2(cos(angle), sin(angle));
        vec4  ta = turned(by, a[low]), tb = turned(by, b[low]);
        a[low] = a[top] - ta;
        b[low] = b[top] - tb;
        a[top] += ta;
        b[top] += tb;
    }
    memoryBarrierShared();
    barrier();
    for (int i = 2 * own; i < 2 * own + 2; i++) {
        imageStore(one, place(i), a[i]);
        imageStore(two, place(i), b[i]);
    }
}
