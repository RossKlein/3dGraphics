#version 460 core
#include "common/frame.glsl"
#include "common/rock.glsl"
#include "common/sandstone.glsl"
#include "common/bare.glsl"
#include "common/ground.glsl"
#include "common/farland.glsl"
#include "common/light.glsl"
#include "common/surface.glsl"

// The land beyond the rings, in the colours that those have at their edge.  It is too far off for trees, so a forest is drawn as light and
// dark crowns on the ground.

in vec3 vRelPos;    // camera-relative, world axes

layout(binding = 26) uniform sampler2D farColour;    // rgb: of the soil or of the forest on it, a: how bare the rock is
layout(binding = 27) uniform sampler2D farLook;      // r: how damp the climate is, g: how white the rock, b: how closed the leaves are overhead
layout(binding = 28) uniform sampler2D farSun;       // how much sun gets there past the land around, 0 to 1

// ---- To tune ----------------------------------------------------------------
const vec3  FOREST   = vec3(1.0);             // times the colour of forests, to match the real trees beside them
const float FOREST_SHADED = 0.18;            // how much darker that is while those have shadows, as in common/soil.glsl
const vec2  CROWNS   = vec2(26.0, 90.0);      // metres across single crowns, and groups of them
const vec2  MOTTLED  = vec2(0.34, 0.22);      // how much lighter and darker those are
const vec2  CROWN_GONE = vec2(0.35, 0.9);     // of a crown, how wide pixels are over which single ones melt into one colour

void main() {
    vec2  uv    = farAt(vRelPos.xz), off = vec2(1.0 / vec2(textureSize(farHeight, 0)).x, 0.0);
    vec3  n     = slopeNormal(textureLod(farHeight, uv - off.xy, 0.0).r, textureLod(farHeight, uv + off.xy, 0.0).r,
                              textureLod(farHeight, uv - off.yx, 0.0).r, textureLod(farHeight, uv + off.yx, 0.0).r, SPACING);
    vec4  soil  = texture(farColour, uv);
    vec3  look  = texture(farLook, uv).rgb;
    float pixel = max(length(dFdx(vRelPos.xz)), length(dFdy(vRelPos.xz)));
    vec3  world = vRelPos + uCameraPos;

    // ---- What grows there -----------------------------------------------------
    float single = 1.0 - smoothstep(CROWN_GONE.x, CROWN_GONE.y, pixel / CROWNS.x);
    float group  = 1.0 - smoothstep(CROWN_GONE.x, CROWN_GONE.y, pixel / CROWNS.y);
    float tone   = 1.0 + MOTTLED.x * single * (landNoise(world.xz / CROWNS.x) - 0.5) * 2.0
                       + MOTTLED.y * group * (landNoise(world.xz / CROWNS.y + 19.0) - 0.5) * 2.0;
    vec3  colour = soil.rgb * mix(vec3(1.0), FOREST * tone * (1.0 - FOREST_SHADED * uFar.w), look.b);

    // ---- Bare rock, as the ground has it --------------------------------------
    float bare = bareRock(world, n, soil.a, pixel);
    if (bare > 0.0) colour = mix(colour, sandstoneColour(look.g, world, smoothstep(0.75, 0.45, n.y), 0.0, 0.0, look.r, length(vRelPos)), bare);

    // ---- In the shadow of the land around -------------------------------------
    // The light pass does not know of it, as the shadow map does not reach here.  So the colour takes what that shadow leaves of the light.
    float sun = texture(farSun, uv).r;
    if (sun < 1.0) colour *= sunAndSky(n, sun) / max(sunAndSky(n, 1.0), vec3(1e-3));

    writeSurface(Surface(colour, n, n, AS_PLAIN, 0.0, 0.0));
}
