// How the wind moves what grows.  Needs common/frame.glsl.  Every pass that draws a thing has to move it alike, its shadow too.

const float GUST_SPEED = 0.7;    // of that of the clouds

// 0 to 1: gusts that travel over the land, at a place in the world.  In fixed directions: turning them about with the wind would
// sweep them over places far from the world's middle.
float gustAt(vec2 pos) {
    vec2 p = pos - GUST_SPEED * uDrift;
    return 0.5 + 0.28 * sin(p.x / 23.0 + 1.6 * sin(p.y / 47.0)) + 0.22 * sin(p.y / 17.0 + p.x / 31.0 + 1.1 * sin(p.x / 13.0));
}

// Metres that a whole tree is pushed aside, trunk and all, which is hardly anything, up metres above its foot, which stands at pos.  own, 0 to 1, is its own number.
vec2 treeSway(vec2 pos, float up, float own) {
    float gust = gustAt(pos), beat = uAirSeconds * (0.85 + 0.35 * own) + 6.2831853 * own;
    vec2  push = uWind.xy * (0.20 + 0.75 * gust + (0.10 + 0.22 * gust) * sin(beat));
    push      += vec2(-uWind.y, uWind.x) * (0.14 * sin(0.73 * beat + 2.0));
    return push * (uWind.z * up * up / 18000.0);
}

// How far out on a branch something is, metres, if the trunk stands upright.  at is on the tree, away from its middle.
float branchReach(vec3 at) { return length(at.xz) * clamp(0.12 * at.y - 0.4, 0.0, 1.0); }

// What branches move besides, with their leaves: along with the gusts and up and down, more the further out they reach, which
// is reach metres.  at is on the tree, away from its middle, and pos where that stands.
vec3 branchSway(vec2 pos, vec3 at, float reach, float own) {
    // none at the trunk, which is never quite straight
    float out_ = max(reach - 2.0, 0.0);
    float beat = 1.9 * uAirSeconds + dot(at, vec3(0.31, 0.17, 0.37)) + 6.2831853 * own;
    vec2  push = uWind.xy * (gustAt(pos) - 0.3 + 0.35 * sin(0.7 * beat + 1.0));
    return uWind.z * out_ * vec3(0.026 * push, 0.014 * sin(beat)).xzy;
}

// About how fast that is, metres a second.
float branchSpeed(float reach) { return uWind.z * max(reach - 2.0, 0.0) * 0.015; }

// The trembling of leaves.
vec3 flutter(vec3 at) {
    float t = 5.1 * uAirSeconds + dot(at, vec3(1.9, 1.3, 2.3));
    return (0.012 + 0.035 * uWind.z) * vec3(sin(t), 0.7 * sin(1.31 * t + 1.0), sin(0.83 * t + 2.0));
}