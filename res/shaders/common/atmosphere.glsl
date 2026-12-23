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
