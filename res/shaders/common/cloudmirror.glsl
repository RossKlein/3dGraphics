// The clouds as water mirrors them: a small picture of the whole sky, seen from the sea and not from the camera, so that it has their undersides
// also from high up and does not depend on where one looks.  CloudRenderer has clouds/march.glsl draw it, a part in every frame.
// Needs common/frame.glsl.

layout(binding = 18) uniform sampler2D cloudMirror;    // light, and the share of the sky behind that is seen through
layout(std140, binding = 5) uniform CloudMirror {
    vec2 uMirrorOff;    // metres along x and z from where it was drawn to the camera, both in the air, which drifts
};

const float MIRROR_CLOUDS_AT = 1800.0;    // metres above the sea at which clouds are mirrored in exactly the right place
const float MIRROR_TEXEL     = 0.006;     // radians to a texel
const float MIRROR_LEVELS    = 5.0;       // of ever smaller pictures, the last

// Where in the picture a direction is, which need not be a unit vector but has to point up.  The horizon runs along its four sides.
vec2 mirrorPlace(vec3 to) {
    vec2 flat_ = to.xz / (abs(to.x) + abs(to.y) + abs(to.z));
    return 0.5 + 0.5 * vec2(flat_.x + flat_.y, flat_.x - flat_.y);
}

vec3 mirrorDirection(vec2 place) {
    vec2 at    = place * 2.0 - 1.0;
    vec2 flat_ = 0.5 * vec2(at.x + at.y, at.x - at.y);
    return normalize(vec3(flat_.x, max(1.0 - abs(flat_.x) - abs(flat_.y), 0.0), flat_.y));
}

// The direction from where the picture was drawn to the cloud that is seen towards to from another place: off metres beside it along x and z,
// and high metres above the sea.
vec3 mirrorTowards(vec3 to, vec2 off, float high) {
    float up = max(MIRROR_CLOUDS_AT - high, 100.0);
    return vec3(to.x * up + off.x * to.y, to.y * MIRROR_CLOUDS_AT, to.z * up + off.y * to.y);
}

// Lays the clouds over the sky as water mirrors it.  rel: the place on the water, camera-relative; to: a unit vector to what it mirrors;
// rough: square of the slope of waves that are too small to be seen, which blur it.
vec3 withClouds(vec3 sky, vec3 rel, vec3 to, float rough) {
    vec3  at     = mirrorTowards(vec3(to.x, max(to.y, 0.001), to.z), uMirrorOff + rel.xz, rel.y + uCameraPos.y);
    vec4  clouds = textureLod(cloudMirror, mirrorPlace(at), min(log2(1.0 + sqrt(rough) / MIRROR_TEXEL), MIRROR_LEVELS));
    return sky * clouds.a + clouds.rgb;
}
