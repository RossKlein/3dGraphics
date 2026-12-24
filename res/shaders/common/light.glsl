// How sun and sky light a surface, the same for ground, rock and whatever else stands in the world.
// Needs common/frame.glsl.

// Colours are gamma-encoded and the pipeline has no gamma step, so light is added up as real light and encoded here.
// Adding it up encoded instead makes everything that faces away from the sun nearly black.

// The exponent of that encoding.  A display would undo 1 / 2.2; less is taken, or sun and shade come out so close that
// the shape of the ground cannot be read.
const float LIGHT_ENCODE = 1.0 / 1.45;

const float SUN_STRENGTH = 0.75;
const vec3  SUN_HIGH     = vec3(1.0, 0.97, 0.9);
const vec3  SUN_LOW      = vec3(1.0, 0.76, 0.5);
// How far past a face's edge to the sun it still gets a little of it, as a sine: some 5 degrees.  Without it the edge
// of the shade is as hard as the edges of the triangles.
const float SUN_WRAP     = 0.09;
// Bluish, and nearly all the light there is for what is turned from the sun, so strong enough to show its shape.  Most
// of it comes from above, and more from the sun's side of the sky than from the other, so that faces in shade differ.
const vec3  SKY_LIGHT    = vec3(0.47, 0.52, 0.62);
const float SKY_LEVEL    = 0.6;     // on an upright face
const float SKY_UP       = 0.26;    // more on one that looks up, as much less on one that looks down
const float SKY_SUNWARD  = 0.14;    // and towards the sun's azimuth
// Thrown back by sunlit ground, mostly onto what faces down or sideways.
const vec3  GROUND_LIGHT = vec3(0.075, 0.07, 0.055);
// Of the sky's light, what is left of it at night, so that the land can still be made out under a black sky.
const float NIGHT_SKY    = 0.3;
// Of the light the ground throws back, what still reaches a point that the sun does not: the ground round a shadow is
// mostly in it too.
const float GROUND_LIGHT_SHADED = 0.3;

// The share of the direct sunlight that the shadow map lets through to the pixel being shaded.  Set once by whoever
// looks it up, before anything is lit, so that every kind of surface at that pixel is in the same shadow.
float sunReach = 1.0;

// The light on a surface, encoded, to be multiplied with its colour.  n is its unit normal and lit the share of the
// direct sunlight that reaches it, 1 unless something stands in the way.
vec3 sunAndSky(vec3 n, float lit) {
    lit *= sunReach;
    // The sky goes dim at night, and a sun below the horizon lights nothing.
    float day = mix(NIGHT_SKY, 1.0, smoothstep(-0.2, 0.25, uSunDir.y));
    float up  = smoothstep(-0.1, 0.05, uSunDir.y);
    // Warmer the lower the sun is, against the blue of the sky.
    vec3  warm = mix(SUN_HIGH, SUN_LOW, 1.0 - smoothstep(0.0, 0.5, uSunDir.y));

    vec2  sunward = uSunDir.xz / max(length(uSunDir.xz), 1e-4);
    // Turns smoothly into none, SUN_WRAP past the edge.
    float facing  = dot(n, uSunDir);
    float direct  = facing > SUN_WRAP ? facing : pow(max(facing + SUN_WRAP, 0.0), 2.0) / (4.0 * SUN_WRAP);

    vec3 sky  = SKY_LIGHT * ((SKY_LEVEL + SKY_UP * n.y + SKY_SUNWARD * dot(n.xz, sunward)) * day);
    vec3 sun  = warm * (SUN_STRENGTH * direct * up * lit);
    vec3 back = GROUND_LIGHT * ((1.0 - 0.5 * n.y) * up * day * mix(GROUND_LIGHT_SHADED, 1.0, lit));
    return pow(sky + sun + back, vec3(LIGHT_ENCODE));
}
