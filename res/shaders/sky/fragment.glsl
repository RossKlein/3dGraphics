#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
in  vec2 uv;
out vec4 fragColor;

// ---- The sun ----
// It has four looks, by its height as sunHeight() has it, that turn into each other.  NOON: a small round disc with
// streaks in a soft glow.  DAY: the same with a wider glow, in which the disc is lost.  Then no streaks, but a wide white
// glare that washes out the sky.  LOW: a larger disc, coloured, in a warm glow.  When each is there, and the wide glare, are in
// common/atmosphere.glsl, as haze has that too.

// Sizes in radians, for the four looks in the order above.
const vec4  DISC       = vec4(0.018, 0.020, 0.022, 0.032);    // radius
const vec4  DISC_SOFT  = vec4(0.012, 0.024, 0.030, 0.005);    // and what its edge fades over
const vec4  GLOW       = vec4(0.95,  1.00,  0.95,  0.55);     // close round the disc: how strong
const vec4  GLOW_SIZE  = vec4(0.080, 0.105, 0.11,  0.070);    // and how wide
const vec4  STREAKS    = vec4(0.42,  0.42,  0.0,   0.0);
const float STREAK_LENGTH = 0.065;

const vec3  SUN_YELLOW = vec3(1.0, 0.86, 0.50);

// How bright they are, where 1 is white and more is for the tonemapping to make something of.
const float DISC_BRIGHT = 5.0;

// 14 rays of uneven length, as a lens draws them.  off is the way from the sun on the picture.
float streaks(vec2 off, float a) {
    float turn = atan(off.y, off.x) + 0.2;
    float ray  = pow(abs(cos(7.0 * turn)), 9.0);
    float size = STREAK_LENGTH * (1.0 + 0.45 * cos(2.0 * turn + 0.9) + 0.35 * cos(5.0 * turn));
    return ray * exp(-a / max(size, 0.02));
}

vec3 withSun(vec3 sky, vec3 viewRay, vec3 ray) {
    float shines = sunShines();
    if (shines <= 0.0) return sky;
    vec4  look = sunLook();
    float low  = look.w;
    // The wide glare goes by the angle from the sun, but what is near it by the picture: there a wide view would
    // pull a circle out into an egg.
    sky = withGlare(sky, ray);

    vec3 sun = mat3(uView) * uSunDir;
    if (sun.z > -0.05) return sky;
    vec2  off = (viewRay.xy / -viewRay.z - sun.xy / -sun.z) * -sun.z;
    float a   = length(off);
    sky = withLight(sky, mix(SUN_WHITE, mix(SUN_YELLOW, uSunColor, 0.4), low)
                    * (shines * (dot(look, GLOW) * exp(-a / dot(look, GLOW_SIZE)) + dot(look, STREAKS) * streaks(off, a))));

    float soft = dot(look, DISC_SOFT);
    float disc = 1.0 - smoothstep(-0.5 * soft, 0.5 * soft, a - dot(look, DISC));
    return mix(sky, DISC_BRIGHT * mix(vec3(1.0), vec3(1.0, 0.88, 0.62), low), disc * smoothstep(-0.002, 0.002, ray.y));
}

void main() {
    vec2 ndc     = uv * 2.0 - 1.0;
    // The inverse of the projection's scale terms is the tangent of half the FOV.
    vec3 viewRay = normalize(vec3(ndc.x * (1.0 / uProjection[0][0]),
                                  ndc.y * (1.0 / uProjection[1][1]),
                                  -1.0));
    // Rotate to world space: a rotation's inverse is its transpose.
    vec3 ray = normalize(transpose(mat3(uView)) * viewRay);

    vec3  colour = withSun(skyAbove(ray, uTimeOfDay, horizonDip()), viewRay, ray);
    // Less than one step of brightness of noise, or the glare would show as rings.
    float grain  = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    fragColor = vec4(colour + grain / 255.0, 1.0);
}
