// Bends the picture of the flat world as if that were a ball, see Rounding.java, which has to do the same.  Needs common/frame.glsl, which
// holds the camera that the picture was drawn with.
uniform float uOver;                                // height above the ball in its radii, 0 if the world is flat
uniform vec3  uSeenRight, uSeenUp, uSeenAhead;      // of the camera that is shown, the first two as long as half the picture at a distance of 1

const float QUARTER = 1.57079633;

// Which way the flat world has what is seen in some way on the ball.  Where the world only begins to be round, 1 + uOver is just 1 to the
// graphics card, so nothing may be the small difference of two large numbers.
vec3 flatRay(vec3 ray) {
    float across = length(ray.xz), away = 1.0 + uOver;
    float below  = uOver * (1.0 + away), sunk = atan(sqrt(below));    // away * away - 1, and how far below eye level the horizon is
    if (across < 1e-6) return ray;
    float sine, down;    // of the angle from straight down
    float inside = ray.y * ray.y - across * across * below;           // of the rim if above 0
    if (ray.y < 0.0 && inside > 0.0) {
        // Where it meets the ball, as the angle there between the foot of the camera and that place, seen from the middle.
        float sineArc = across * below / (away * -ray.y + sqrt(inside));
        float arc     = atan(sineArc / sqrt(max(1.0 - sineArc * sineArc, 1e-6))), part = min(arc / sunk, 1.0);
        // As far as that along the flat ground, but the last of it goes on to the horizon.
        float tangent = arc / uOver / max(1.0 - part * part * part * part, 1e-6);
        down = 1.0 / sqrt(1.0 + tangent * tangent);
        sine = tangent * down;
    } else {
        float angle = QUARTER * (atan(ray.y, across) + sunk) / (QUARTER + sunk);    // above the horizon
        sine = cos(angle);
        down = -sin(angle);
    }
    return vec3(ray.x * sine / across, -down, ray.z * sine / across);
}

// Where the picture has what is shown at a place of the screen, both 0 to 1.
vec2 placeInPicture(vec2 uv) {
    vec2 at   = uv * 2.0 - 1.0;
    vec3 seen = mat3(uView) * flatRay(normalize(uSeenAhead + at.x * uSeenRight + at.y * uSeenUp));
    return 0.5 + 0.5 * vec2(uProjection[0][0], uProjection[1][1]) * seen.xy / max(-seen.z, 1e-4);
}

// Towards the horizon much of the picture falls on one pixel of the screen, which has to be the mean of it, or it would glitter.
vec3 meanAlong(sampler2D picture, vec2 at, vec2 way, float pixels) {
    int  reads = int(min(ceil(pixels), 8.0));
    vec3 sum   = vec3(0.0);
    for (int i = 0; i < reads; i++) sum += max(textureLod(picture, at + way * ((float(i) + 0.5) / float(reads) - 0.5), 0.0).rgb, 0.0);
    return sum / float(reads);
}
