#version 460 core
// The map around the camera, north up, with an arrow for the camera itself.

in  vec2 vPlace;
out vec4 outColor;

layout(binding = 0) uniform sampler2D map;  // alpha 0 where nothing is known yet

uniform float uPixels;      // half the map's side
uniform vec2  uMap;         // the camera's place in the texture, x and z
uniform float uReach;       // how far the map reaches, in the same measure
uniform vec2  uHeading;     // sine and cosine, clockwise from north

const vec4  UNKNOWN = vec4(0.0, 0.0, 0.0, 0.55);    // as the panels of the HUD
const vec3  BORDER  = vec3(0.08);
const float CORNER  = 6.0;      // pixels, as is BORDER_WIDE
const float BORDER_WIDE = 2.0;

void main() {
    vec2 pixel = vPlace * uPixels;

    // z runs south, which is down
    vec4 known  = texture(map, uMap + vec2(vPlace.x, -vPlace.y) * uReach);
    vec4 colour = mix(UNKNOWN, vec4(known.rgb / max(known.a, 1e-3), 1.0), known.a);

    // An arrowhead that points where the camera looks, by its rough distance in pixels.
    float scale = max(uPixels / 150.0, 1.0);
    vec2  q     = vec2(pixel.x * uHeading.y - pixel.y * uHeading.x, dot(pixel, uHeading)) / scale;
    float arrow = max((abs(q.x) - (10.0 - q.y) * 0.45) * 0.912, (-3.0 - 0.6 * abs(q.x) - q.y) * 0.857) * scale;
    colour = mix(colour, vec4(0.0, 0.0, 0.0, 1.0), 1.0 - smoothstep(1.5, 2.5, arrow));
    colour = mix(colour, vec4(1.0, 0.8, 0.27, 1.0), 1.0 - smoothstep(-0.5, 0.5, arrow));

    // Rounded corners and a thin border.
    vec2  beyond = abs(pixel) - (uPixels - CORNER);
    float edge   = length(max(beyond, 0.0)) + min(max(beyond.x, beyond.y), 0.0) - CORNER;
    colour = mix(colour, vec4(BORDER, 1.0), smoothstep(-BORDER_WIDE - 0.5, -BORDER_WIDE + 0.5, edge));
    outColor = vec4(colour.rgb, colour.a * (1.0 - smoothstep(-1.0, 0.0, edge)));
}
