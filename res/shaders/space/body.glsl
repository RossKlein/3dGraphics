#version 460 core
#include "common/frame.glsl"

// The sun, or a planet lit by it, as a ball, and what is around it: a glow, or dust, and air for the
// Earth.  All is in radii of that ball.

in vec2 uv;

// Light added, its alpha 0 as nothing solid may darken it, see light/fragment.glsl; and how much of what is behind still shows.
layout(location = 0, index = 0) out vec4 light;
layout(location = 0, index = 1) out vec4 through;

uniform vec3  uTowards;    // unit vector from the camera to its middle
uniform vec3  uSun;        // from there to the middle of the sun
uniform vec3  uColour;     // of the glow of the sun, or of the dust near a planet. The ball itself is painted with uMap
uniform float uAway;       // to its middle
uniform float uRadius;     // metres
uniform bool  uAround;     // what is around it is drawn, and not the ball
uniform bool  uShines;
uniform bool  uAiry;                      // has air around it and not dust
uniform vec3  uMapLight;                  // factors for the colours of uMap
uniform float uMapColourful;              // 1 is as it has them, 0 is grey
uniform vec3  uPole, uMiddle, uEast;      // how that is turned, see Globe

layout(binding = 0) uniform sampler2D uMap;    // from 180 degrees west to 180 east, the north at the top

#include "space/ray.glsl"
#include "space/allround.glsl"
#include "common/hash.glsl"

// To tune: how bright the sun is, from close by and from far off. Up close it is darker, as if the eye had closed, or it would be a white disc.
const float SUN_BRIGHT = 1.0,  SUN_BRIGHT_FAR = 5.0;
const vec2  SUN_FAR    = vec2(5.0, 40.0);       // radii from its middle over which that changes
// Its map only says how much light comes from each place, and the hotter that is the whiter it is.
const float SUN_MEAN   = 0.15;                  // of the map
const float SUN_PATCHY = 0.42;                  // to tune: 0 is even, 1 as much as the map has it, with black between
const vec3  SUN_COOL   = vec3(1.0, 0.38, 0.05), SUN_HOT = vec3(1.0, 0.76, 0.36);    // real light, where it is dimmest and brightest
const vec2  SUN_HEAT   = vec2(0.55, 2.2);       // times the mean, where those are
const vec2  GLOW       = vec2(0.60, 0.05);      // of the sun, close round it and far
const vec2  GLOW_WIDE  = vec2(0.018, 0.140);    // radians
const float GLOW_ENDS  = 1.1;
const float NIGHT      = 0.010;                 // of the light, what is left on the side away from the sun
// The dust near a planet hides what is behind it and is lit by the sun like anything else, so it does not glow.
const vec3  DUST       = vec3(0.42, 0.36, 0.30);    // gamma-encoded, with a little of the colour of the planet
const float DUST_THICK = 0.30;                  // to tune: how much it hides, right above the ground
const float DUST_HIGH  = 0.025;                  // and how far up it reaches
const float DUST_LIT   = 0.16;                  // of the light on it
const float DUST_PATCHY = 0.5;                  // 0 is even
// The Earth has a thin line of air instead.
const vec3  AIR        = vec3(0.42, 0.66, 1.0);
const float AIR_THICK  = 0.40, AIR_HIGH = 0.016, AIR_LIT = 0.35;

// out_: from the middle of the ball to a place on it
vec3 onMap(vec3 out_) {
    float east = atan(dot(out_, uEast), dot(out_, uMiddle)) / 6.2831853 + 0.5;
    vec2  at   = vec2(east, acos(clamp(dot(out_, uPole), -1.0, 1.0)) / 3.1415927);
    vec3  colour = allRound(uMap, at, 1.0);
    return max(mix(vec3(dot(colour, vec3(0.2126, 0.7152, 0.0722))), colour, uMapColourful), 0.0) * uMapLight;
}

// Soft random patches, 0 to 1, about one to each step of 1.
float patches(vec3 at) {
    ivec3 cell = ivec3(floor(at));
    vec3  in_  = at - vec3(cell);
    in_ = in_ * in_ * (3.0 - 2.0 * in_);
    vec4  low  = vec4(rockHash(cell), rockHash(cell + ivec3(1, 0, 0)), rockHash(cell + ivec3(0, 1, 0)), rockHash(cell + ivec3(1, 1, 0)));
    vec4  high = vec4(rockHash(cell + ivec3(0, 0, 1)), rockHash(cell + ivec3(1, 0, 1)), rockHash(cell + ivec3(0, 1, 1)), rockHash(cell + ivec3(1, 1, 1)));
    vec4  mid  = mix(low, high, in_.z);
    vec2  row  = mix(mid.xz, mid.yw, in_.x);
    return mix(row.x, row.y, in_.y);
}

// How much sun there is over a place of the ball: some still beyond where it has set.
float airLit(vec3 out_) { return smoothstep(-0.35, 0.6, dot(out_, normalize(uSun - out_))); }

void main() {
    vec3  ray    = rayAt(uv);
    float sine   = length(cross(ray, uTowards)), cosine = dot(ray, uTowards);
    float beyond = atan(sine, cosine) - asin(min(1.0 / uAway, 1.0));    // radians outside its edge
    // How much of that a pixel is there, which is less away from the middle of the picture.  In the middle of the ball this is 0.
    float pixel  = max(length(vec2(dFdx(beyond), dFdy(beyond))), 0.25 * pixelWide(uv));
    float cover  = clamp(0.5 - beyond / pixel, 0.0, 1.0);
    vec3  own    = pow(uColour, vec3(2.2)), dust = pow(uAiry ? AIR : mix(DUST, uColour, 0.25), vec3(2.2)) * (uAiry ? AIR_LIT : DUST_LIT);

    if (uAround) {
        vec3  glow;
        float hides = 0.0;
        if (uShines) {
            glow = own * dot(GLOW, exp(-max(beyond, 0.0) / GLOW_WIDE));
            // Down to nothing, or one sees where it is cut off.
            float fades = 1.0 - smoothstep(0.0, GLOW_ENDS, beyond);
            glow *= fades * fades;
        } else {
            // By where the ray comes nearest to the ball, which is where the camera is if it leads away from it.
            vec3  nearest = ray * uAway * max(cosine, 0.0) - uTowards * uAway;
            float high    = max(length(nearest) - 1.0, 0.0);
            hides = uAiry ? AIR_THICK * exp(-high / AIR_HIGH) : DUST_THICK * exp(-high / DUST_HIGH);
            // Only what is before the camera counts.
            hides *= 0.5 + 0.5 * tanh(clamp(cosine * uAway / 0.8, -5.0, 5.0));
            if (!uAiry) {
                // Drawn out along its middle, as if it went round.  From far off the patches are smaller than a pixel.
                vec3  at    = nearest * vec3(2.2, 4.0, 2.2);
                float patch_ = 0.65 * patches(at + 40.0) + 0.35 * patches(at * 2.3 + 90.0);
                hides *= mix(1.0, 2.0 * smoothstep(0.2, 0.85, patch_), DUST_PATCHY * clamp(1.0 - 12.0 * pixel * uAway, 0.0, 1.0));
            }
            glow = dust * hides * airLit(normalize(nearest));
        }
        glow  *= 1.0 - cover;
        hides *= 1.0 - cover;
        if (max(hides, max(glow.r, max(glow.g, glow.b))) < 1e-7) discard;
        light   = vec4(encoded(glow), 0.0);
        through = vec4(vec3(1.0 - hides), 1.0);
        return;
    }

    if (cover <= 0.0) discard;
    float root = sqrt(max(1.0 - uAway * uAway * sine * sine, 0.0));
    float hit  = uAway * cosine - root;                     // radii to it, or to where it comes nearest at the edge
    vec3  out_ = normalize(ray * hit - uTowards * uAway);
    vec3  colour;
    if (uShines) {
        float heat = mix(1.0, onMap(out_).g / SUN_MEAN, SUN_PATCHY);
        colour = mix(SUN_COOL, SUN_HOT, smoothstep(SUN_HEAT.x, SUN_HEAT.y, heat)) * heat
               * mix(SUN_BRIGHT, SUN_BRIGHT_FAR, smoothstep(SUN_FAR.x, SUN_FAR.y, uAway)) * mix(0.65, 1.0, max(-dot(out_, ray), 0.0));
    } else {
        // The sun is so near that it stands elsewhere in the sky of each place.
        colour = onMap(out_) * (NIGHT + max(dot(out_, normalize(uSun - out_)), 0.0));
        // There is more of the dust before the ball towards its edge.
        colour = mix(colour, dust * airLit(out_), (uAiry ? AIR_THICK : 0.8 * DUST_THICK) * pow(1.0 - max(-dot(out_, ray), 0.0), 3.0));
    }
    light        = vec4(encoded(max(colour, 0.0)) * cover, 0.0);
    through      = vec4(vec3(1.0 - cover), 1.0);
    // The projection has no far plane, so depth = 1 - near / distance along the middle of the picture.
    float along  = -(mat3(uView) * ray).z * hit * uRadius;
    gl_FragDepth = 1.0 + 0.5 * uProjection[3][2] / max(along, 1e-3);
}