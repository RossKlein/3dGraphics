#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
in  vec2 uv;
out vec4 fragColor;

// tod: 0=midnight  0.25=dawn  0.5=noon  0.75=dusk
vec3 skyColor(vec3 ray, vec3 sun, float tod) {
    vec3 f = skyFactors(tod);

    vec3 zenDay   = vec3(0.06, 0.28, 0.80);
    vec3 zenDusk  = vec3(0.08, 0.06, 0.18);
    vec3 zenNight = vec3(0.01, 0.01, 0.05);

    vec3 zenith  = zenDay * f.x + zenDusk * f.y + zenNight * f.z;
    vec3 horizon = horizonColor(tod);

    // Below the horizon: clamp y to 0, so mix() outputs the pure horizon colour.
    // This lets the terrain's depth haze blend seamlessly into the sky background
    // instead of cutting to a hard ground colour.
    float h  = clamp(ray.y, 0.0, 1.0);
    vec3 sky = mix(horizon, zenith, h);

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
