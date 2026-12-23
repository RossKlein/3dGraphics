// Colour of the atmosphere over the day, shared so that distance haze blends
// into the sky.  tod: 0=midnight  0.25=dawn  0.5=noon  0.75=dusk

// Weights of the day (x), dawn/dusk (y) and night (z) palettes.
vec3 skyFactors(float tod) {
    float dayF  = smoothstep(0.30, 0.48, tod)
                - smoothstep(0.52, 0.70, tod);
    float ddF   = max(smoothstep(0.18, 0.25, tod) - smoothstep(0.25, 0.40, tod),
                      smoothstep(0.60, 0.75, tod) - smoothstep(0.75, 0.82, tod));
    float nightF = 1.0 - clamp(dayF + ddF, 0.0, 1.0);
    return vec3(dayF, ddF, nightF);
}

vec3 horizonColor(float tod) {
    vec3 horDay   = vec3(0.65, 0.85, 1.00);
    vec3 horDusk  = vec3(0.95, 0.38, 0.08);
    vec3 horNight = vec3(0.03, 0.03, 0.08);

    vec3 f = skyFactors(tod);
    return horDay * f.x + horDusk * f.y + horNight * f.z;
}

// The sky without the sun.  ray is a unit vector in world space.
vec3 skyGradient(vec3 ray, float tod) {
    vec3 f = skyFactors(tod);

    vec3 zenDay   = vec3(0.06, 0.28, 0.80);
    vec3 zenDusk  = vec3(0.08, 0.06, 0.18);
    vec3 zenNight = vec3(0.01, 0.01, 0.05);

    vec3 zenith  = zenDay * f.x + zenDusk * f.y + zenNight * f.z;
    vec3 horizon = horizonColor(tod);

    // Below the horizon: clamp y to 0, so mix() outputs the pure horizon colour.
    // This lets the terrain's depth haze blend seamlessly into the sky background
    // instead of cutting to a hard ground colour.
    float h = clamp(ray.y, 0.0, 1.0);
    return mix(horizon, zenith, h);
}
