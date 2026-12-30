#version 460 core
#include "common/surface.glsl"

// Defines supplied by NestShader: SLOPE that a full channel stands for, and the metres that a texture covers, TWIGS_METRES and BARK_METRES.

const float WOUND = 0.0, TANGLED = 1.0, BARK = 2.0;    // layers, see NestTexture

in vec3 vRelPos;
in vec3 vNormal;
in vec4 vColour;    // and what it belongs to: 0 an egg, 1 the wall of the bowl to 2 its floor, 3 a twig
in vec2 vPlace;
in vec2 vAcross;

layout(binding = 0) uniform sampler2DArray colours;    // and in the fourth channel the height
layout(binding = 1) uniform sampler2DArray slopes;

uniform float uSwings;    // metres a second that the wind moves it by

// Colour and height.  Adds how much the surface rises over a pixel to the right and upward, metres.
vec4 covered(float layer, float metres, vec2 at, vec2 dx, vec2 dy, float share, inout vec2 rises) {
    vec2 slope = (textureGrad(slopes, vec3(at, layer), dx, dy).rg * (255.0 / 127.5) - 1.0) * SLOPE;
    rises += share * metres * vec2(dot(slope, dx), dot(slope, dy));
    return share * textureGrad(colours, vec3(at, layer), dx, dy);
}

void main() {
    // For the shadow too, or the triangles would show on the egg, which comes to fill the picture.
    vec3 normal = normalize(vNormal), facet = normal, colour = vColour.rgb;
    vec3 px = dFdx(vRelPos), py = dFdy(vRelPos);
    vec2 dx = dFdx(vPlace), dy = dFdy(vPlace), ax = dFdx(vAcross) / TWIGS_METRES, ay = dFdy(vAcross) / TWIGS_METRES;

    if (vColour.a > 0.5) {
        vec2 rises = vec2(0.0);
        if (vColour.a > 2.5) {
            vec4 c = covered(BARK, BARK_METRES, vPlace, dx, dy, 1.0, rises);
            colour *= c.rgb * 1.77;    // which is grey, and 1 on the whole
        } else {
            float floorShare = smoothstep(0.0, 1.0, vColour.a - 1.0);
            vec4  c = vec4(0.0);
            if (floorShare < 1.0) c += covered(WOUND, TWIGS_METRES, vPlace, dx, dy, 1.0 - floorShare, rises);
            if (floorShare > 0.0) c += covered(TANGLED, TWIGS_METRES, vAcross / TWIGS_METRES, ax, ay, floorShare, rises);
            colour *= c.rgb * mix(0.45, 1.15, c.a);
        }
        vec3  r1 = cross(py, normal), r2 = cross(normal, px);
        float det  = dot(px, r1);
        vec3  bent = abs(det) * normal - sign(det) * (rises.x * r1 + rises.y * r2);
        if (dot(bent, bent) > 1e-20) normal = normalize(bent);
    }
    writeSurface(Surface(colour, normal, facet, AS_PLAIN, min(uSwings, 1.0), 1.0));
}
