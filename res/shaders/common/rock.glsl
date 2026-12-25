// The colour of rock, shared so that the ground between rocks matches them.
//
// Needs common/frame.glsl.

// Of the world, see RockColouredShader.
uniform vec3 dampLight, dampDark;    // the stone of humid places
uniform vec3 dryLight, dryDark;      // the stone of arid ones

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

// ---- Colour ---------------------------------------------------------

const float STONE_TONE = 0.55;    // where between the dark and the light of a stone its one colour lies
const float STONE_OWN  = 0.04;    // how far one rock is lighter or darker than the next

// One even colour to a climate: what varies over a surface is left to the light.
//
// damp: of the climate, 0 to 1.  own: -1 to 1, the rock's own difference, 0 for the ground.  height: metres above sea
// level.
vec3 rockColour(float damp, float own, float height) {
    // Which stone, with the same limits as the shingle has.
    float slate  = smoothstep(0.35, 0.6, damp);
    vec3  dark   = mix(dryDark, dampDark, slate);
    vec3  colour = mix(dark, mix(dryLight, dampLight, slate), STONE_TONE) * (1.0 + STONE_OWN * own);

    // Wet and dark just above the sea.
    float wet = 1.0 - smoothstep(0.6, 2.2, height);
    return mix(colour, dark * 0.55, 0.8 * wet);
}
