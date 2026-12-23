#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
in  vec2 uv;
out vec4 fragColor;

// tod: 0=midnight  0.25=dawn  0.5=noon  0.75=dusk
vec3 skyColor(vec3 ray, vec3 sun, float tod) {
    vec3 sky = skyGradient(ray, tod);

    float cosA = dot(ray, sun);
    float disc = smoothstep(0.9994, 0.9998, cosA);
    sky += disc * uSunColor * 3.5 * step(0.0, sun.y);

    float halo = smoothstep(0.975, 0.999, cosA) * (1.0 - disc);
    sky += halo * uSunColor * 0.45 * step(0.0, sun.y);

    return sky;
}

void main() {
    vec2 ndc     = uv * 2.0 - 1.0;
    // The inverse of the projection's scale terms is the tangent of half the FOV.
    vec3 viewRay = normalize(vec3(ndc.x * (1.0 / uProjection[0][0]),
                                  ndc.y * (1.0 / uProjection[1][1]),
                                  -1.0));
    // Rotate to world space: a rotation's inverse is its transpose.
    vec3 worldRay = normalize(transpose(mat3(uView)) * viewRay);

    fragColor = vec4(skyColor(worldRay, uSunDir, uTimeOfDay), 1.0);
}
