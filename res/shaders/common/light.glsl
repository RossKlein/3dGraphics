// How sun and sky light a surface, the same for ground, rock and whatever else stands in the world.
// Needs common/frame.glsl.
#include "common/atmosphere.glsl"
#include "common/surroundings.glsl"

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
const vec3  SKY_LIGHT    = vec3(0.48, 0.52, 0.59);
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
// Of the sky's light by day, what reaches a point that the sun does not, cast in shadow or turned from it: whatever is
// in the way hides a part of the sky as well.  Less makes all shadows darker.
const float SKY_SHADED = 0.62;

// ---- In the shade of a cloud ----
// Nothing stands in the way of the sky there but that cloud, so it is no shadow like that of a tree: lighter, bluer, and lit from above.
// How much of the sun is left is CLOUDY in common/shadow.glsl.
const float CLOUD_OPEN = 0.35;                    // how much of what SKY_SHADED takes the sky keeps: 0 as dark as other shadows, 1 none is taken
const float CLOUD_UP   = 0.22;                    // added to SKY_UP: more sets tops off against sides, which is all the contrast that there is
const vec3  CLOUD_SKY  = vec3(0.90, 1.00, 1.14);  // times the red, green and blue of the sky's light
const float CLOUD_GREY = 0.80;                    // how much less of all three there is if no blue sky is left between the clouds

// ---- Light in the colours of what is around ----
// Only its colour changes by these, and hardly how bright it is.
const float DUSK_TINTS   = 0.42;                     // how far shade takes the colours of the sky at dawn and dusk: 0 stays blue, 1 all of it
const vec3  LEAF_LIGHT   = vec3(0.88, 1.03, 0.78);   // times the light from around where leaves close overhead: green, and a little darker
const float GROUND_TINTS = 0.70;                     // how far light thrown back takes the colour of the ground there

// The share of the direct sunlight that the shadow map lets through to the pixel being shaded.  Set once by whoever
// looks it up, before anything is lit, so that every kind of surface at that pixel is in the same shadow.
float sunReach = 1.0;

// 0 to 1: how much of that pixel is in the shade of a cloud, by shadeOfClouds.  Set as sunReach is.
float underCloud = 0.0;

// The share of the light from around, of the sky and the ground, that things close by let through to that pixel.  Set as sunReach is.
float aroundReach = 1.0;

// Of the light that sunAndSky last gave, the share that came from the sky and the ground around, and not from the sun.
float shareFromAround = 1.0;

// What a surface that lights itself writes as the alpha of the picture: the share of its light that things close by can keep off, which the
// light pass then does.  That of the sun is left to the shadow map, and haze lies in front of them.
float hideableLight(float haze) { return shareFromAround * (1.0 - clamp(haze, 0.0, 1.0)); }

// How much of the sun there is, by its height: none once its shadows go, which ShadowMap fades out below SUN_GONE.  Were
// there any left by then, it would shine through hills and forests.
const float SUN_GONE = 0.02, SUN_WHOLE = 0.10;    // sines of its height
float sunUp() { return smoothstep(SUN_GONE, SUN_WHOLE, uSunDir.y); }

// Times the sky's light on a face with the normal n, for its colour at dawn and dusk: that of the sky low on its side and overhead.  1 by day and
// at night.
vec3 duskTint(vec3 n) {
    float dusk = skyFactors(uTimeOfDay).y;
    if (dusk <= 0.0) return vec3(1.0);
    const vec3 BRIGHT = vec3(0.30, 0.59, 0.11);
    vec3 low  = pow(paleSky(uTimeOfDay, n), vec3(1.0 / LIGHT_ENCODE)), high = pow(skyGradient(vec3(0.0, 1.0, 0.0), uTimeOfDay), vec3(1.0 / LIGHT_ENCODE));
    vec3 sky  = mix(low, high, 0.5 + 0.35 * n.y);
    vec3 tint = sky / max(dot(sky, BRIGHT), 1e-4) * (dot(SKY_LIGHT, BRIGHT) / SKY_LIGHT);
    return mix(vec3(1.0), tint, DUSK_TINTS * dusk * (1.0 - 0.7 * underLeaves));
}

// The light on a surface, encoded, to be multiplied with its colour.  n is its unit normal and lit the share of the
// direct sunlight that reaches it, 1 unless something stands in the way.
vec3 sunAndSky(vec3 n, float lit) {
    lit *= sunReach;
    // The sky goes dim at night, later than the sun.
    float day = mix(NIGHT_SKY, 1.0, smoothstep(-0.2, 0.25, uSunDir.y));
    float up  = sunUp();
    // Warmer the lower the sun is, against the blue of the sky.
    vec3  warm = mix(SUN_HIGH, SUN_LOW, 1.0 - smoothstep(0.0, 0.5, uSunDir.y));

    vec2  sunward = uSunDir.xz / max(length(uSunDir.xz), 1e-4);
    // Turns smoothly into none, SUN_WRAP past the edge.
    float facing  = dot(n, uSunDir);
    float direct  = facing > SUN_WRAP ? facing : pow(max(facing + SUN_WRAP, 0.0), 2.0) / (4.0 * SUN_WRAP);

    float cloudy = underCloud * up * (1.0 - CLOUD_GREY * smoothstep(0.55, 1.0, uClouds.x));
    vec3  sky = SKY_LIGHT * mix(vec3(1.0), CLOUD_SKY, cloudy) * ((SKY_LEVEL + (SKY_UP + CLOUD_UP * cloudy) * n.y + SKY_SUNWARD * dot(n.xz, sunward)) * day);
    // Smooth across the edge to the sun, where the shadow map is not to be trusted.
    sky *= 1.0 - (1.0 - SKY_SHADED) * up * (1.0 - max(lit * smoothstep(-SUN_WRAP, SUN_WRAP, facing), CLOUD_OPEN * cloudy));
    vec3 sun  = warm * (SUN_STRENGTH * direct * up * lit);
    vec3 back = GROUND_LIGHT * ((1.0 - 0.5 * n.y) * up * day * mix(GROUND_LIGHT_SHADED, 1.0, lit));
    sky  *= duskTint(n) * mix(vec3(1.0), LEAF_LIGHT, underLeaves);
    // As bright as it was, in another colour.
    back  = mix(back, groundTint.rgb * dot(back, vec3(0.30, 0.59, 0.11)), GROUND_TINTS * groundTint.a);
    sky  *= aroundReach;
    back *= aroundReach;
    const vec3 BRIGHT = vec3(0.30, 0.59, 0.11);
    shareFromAround = dot(sky + back, BRIGHT) / max(dot(sky + sun + back, BRIGHT), 1e-5);
    return pow(sky + sun + back, vec3(LIGHT_ENCODE));
}
