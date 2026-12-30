#version 460 core

// The noise that clouds are shaped by, worked out once into a texture that repeats along all three axes.
// Defines supplied by CloudShader: DETAIL for the fine one, else that of whole clouds.

layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
layout(binding = 0, r8) writeonly uniform image3D made;

uvec3 hash(ivec3 cell, int salt) {
    uvec3 v = uvec3(cell) * 1664525u + 1013904223u + uint(salt) * 747796405u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    return v;
}
vec3 random(ivec3 cell, int salt) { return vec3(hash(cell, salt) >> 8u) / 16777216.0; }

ivec3 wrapped(ivec3 cell, int cells) { return (cell + cells) % cells; }

// Round lumps: 1 in the middle of each, 0 where they meet.  p goes from 0 to 1.
float lumps(vec3 p, int cells, int salt) {
    p *= float(cells);
    ivec3 cell = ivec3(floor(p));
    float nearest = 1.0;
    for (int i = 0; i < 27; i++) {
        ivec3 at  = cell + ivec3(i % 3, i / 3 % 3, i / 9) - 1;
        vec3  off = vec3(at) + random(wrapped(at, cells), salt) - p;
        nearest = min(nearest, dot(off, off));
    }
    return 1.0 - sqrt(nearest);
}

// Smooth hills and hollows, about -1 to 1.
float hills(vec3 p, int cells, int salt) {
    p *= float(cells);
    ivec3 cell = ivec3(floor(p));
    vec3  f = p - vec3(cell), w = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    float sum = 0.0;
    for (int i = 0; i < 8; i++) {
        ivec3 to = ivec3(i & 1, i >> 1 & 1, i >> 2);
        vec3  g  = random(wrapped(cell + to, cells), salt) * 2.0 - 1.0;
        vec3  s  = mix(1.0 - w, w, vec3(to));
        sum += s.x * s.y * s.z * dot(g, f - vec3(to));
    }
    return 1.4 * sum;
}

float lumpsIn(vec3 p, int cells, int salt) {
    return 0.62 * lumps(p, cells, salt) + 0.26 * lumps(p, 2 * cells, salt + 1) + 0.12 * lumps(p, 4 * cells, salt + 2);
}

void main() {
    vec3 p = (vec3(gl_GlobalInvocationID) + 0.5) / vec3(imageSize(made));
#ifdef DETAIL
    float v = smoothstep(0.10, 0.90, lumpsIn(p, 4, 40));
#else
    float broad = 0.62 * hills(p, 4, 1) + 0.28 * hills(p, 8, 2) + 0.10 * hills(p, 16, 3);
    float v = 0.62 * broad + 0.52 * lumpsIn(p, 5, 10) + 0.16 * lumpsIn(p, 14, 20);
    // so that every value is about as common as any other
    v = smoothstep(EVEN_FROM, EVEN_TO, v);
#endif
    imageStore(made, ivec3(gl_GlobalInvocationID), vec4(v));
}
