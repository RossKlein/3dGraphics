// Value noise in cells of the world, exact however far from its middle.  Needs common/frame.glsl.

// ---- Noise ----------------------------------------------------------

float hash(ivec2 cell, uint seed) {
    uvec2 q = uvec2(cell) * uvec2(1597334673u, 3812015801u);
    uint  n = (q.x ^ q.y ^ seed) * 2246822519u;
    n ^= n >> 15;
    n *= 3266489917u;
    return float(n >> 8) * (1.0 / 16777216.0);
}

// Value noise (x) and its gradient per cell (yz) at the point offset metres from
// the camera.  The camera's cell and its place in it are found apart from the
// offset, which keeps the fraction exact however far from the origin it is.
vec3 noise(vec2 offset, float size, uint seed) {
    vec2  base  = floor(uCameraPos.xz / size);
    vec2  local = (uCameraPos.xz - base * size + offset) / size;
    vec2  whole = floor(local);
    vec2  f     = local - whole;
    ivec2 cell  = ivec2(base) + ivec2(whole);

    float a = hash(cell,               seed);
    float b = hash(cell + ivec2(1, 0), seed);
    float c = hash(cell + ivec2(0, 1), seed);
    float d = hash(cell + ivec2(1, 1), seed);

    vec2  u  = f * f * (3.0 - 2.0 * f);
    vec2  du = 6.0 * f * (1.0 - f);
    float k  = a - b - c + d;
    return vec3(a + (b - a) * u.x + (c - a) * u.y + k * u.x * u.y,
                du * (vec2(b - a, c - a) + k * u.yx));
}
