// How much of the sun the low clouds let through, from the map that clouds/shade.glsl draws.  Needs common/frame.glsl.
// CloudRenderer has the first four of these numbers too.

const float CLOUD_BASE   = 1500.0;     // metres above the sea at which low clouds begin, far over the highest summits
const float CLOUD_PERIOD = 25600.0;    // metres that the map of their shade spans, round where the camera's sunlight comes through
const float CLOUD_SUN    = 0.15;       // the lowest sine of the sun's height that their shade goes by
const float CLOUD_DARK   = 0.18;       // share of the sun under which it does not count: as if none got through
const float CLOUD_CLEAR  = 0.75;       // and from which on it is as if there were no cloud

layout(binding = 10) uniform sampler2D cloudShades;    // of the air, which drifts, where a ray to the sun comes to CLOUD_BASE

vec3 cloudSunward() { return normalize(vec3(uSunDir.x, max(uSunDir.y, CLOUD_SUN), uSunDir.z)); }

// 0 to 1, for a point that is camera-relative.
float cloudLight(vec3 rel) {
    float up = CLOUD_BASE - uCameraPos.y - rel.y;
    if (uWind.w <= 0.0 || up <= 0.0) return 1.0;
    vec3 to = cloudSunward();
    return textureLod(cloudShades, (rel.xz + uCameraPos.xz - uDrift + to.xz * (up / to.y)) / CLOUD_PERIOD, 0.0).r;
}

// 0 in the sun to 1 where a cloud keeps it off.
float shadeOfClouds(vec3 rel) { return 1.0 - smoothstep(CLOUD_DARK, CLOUD_CLEAR, cloudLight(rel)); }
