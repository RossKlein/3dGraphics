// Noise in space, for the colour of rock.

#include "common/hash.glsl"

// ---- Value noise ----------------------------------------------------

// In [0, 1), one random value per unit cell, smoothly blended.  p is counted from the cell called origin, which keeps
// its fraction exact however far out that is.
float rockNoiseAt(vec3 p, ivec3 origin) {
    vec3  corner = floor(p);
    ivec3 c      = ivec3(corner) + origin;
    vec3  f      = p - corner;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(rockHash(c),                  rockHash(c + ivec3(1, 0, 0)), f.x),
                   mix(rockHash(c + ivec3(0, 1, 0)), rockHash(c + ivec3(1, 1, 0)), f.x), f.y),
               mix(mix(rockHash(c + ivec3(0, 0, 1)), rockHash(c + ivec3(1, 0, 1)), f.x),
                   mix(rockHash(c + ivec3(0, 1, 1)), rockHash(c + ivec3(1, 1, 1)), f.x), f.y), f.z);
}
