// Noise for pictures that repeat: at is 0 to 1 across the whole of one, and cells how many cells lie along each of its sides.

vec2 random(ivec2 cell, ivec2 cells, int salt) {
    uvec2 q = uvec2(((cell % cells) + cells) % cells) * uvec2(1597334673u, 3812015801u);
    uint  n = (q.x ^ q.y ^ uint(salt) * 2654435769u) * 2246822519u;
    n ^= n >> 15; n *= 3266489917u; n ^= n >> 13;
    return vec2(n & 65535u, n >> 16) / 65536.0;
}

// How near a place is to the border between two bubbles, 1 on it.
float border(vec2 at, ivec2 cells, int salt) {
    at *= vec2(cells);
    ivec2 low = ivec2(floor(at));
    float first = 9.0, second = 9.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        ivec2 cell = low + ivec2(x, y);
        float far  = length(vec2(cell) + random(cell, cells, salt) - at);
        if (far < first) { second = first; first = far; } else second = min(second, far);
    }
    return 1.0 - clamp((second - first) / 0.55, 0.0, 1.0);
}

float smooth_(vec2 at, ivec2 cells, int salt) {
    at *= vec2(cells);
    ivec2 low = ivec2(floor(at));
    vec2  f = fract(at), u = f * f * (3.0 - 2.0 * f);
    return mix(mix(random(low, cells, salt).x, random(low + ivec2(1, 0), cells, salt).x, u.x),
               mix(random(low + ivec2(0, 1), cells, salt).x, random(low + ivec2(1, 1), cells, salt).x, u.x), u.y);
}