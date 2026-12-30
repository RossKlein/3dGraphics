#version 460 core

// A picture of running water that repeats, with the current going along x.  xy: slope of its ripples along and across the current, about 1 where
// they are steep; z: thin long streaks, 0 to 1; w: a web of foam drawn out along the current, bright where it stays longest.

layout(local_size_x = 8, local_size_y = 8) in;
layout(binding = 0, rgba16f) writeonly uniform image2D current;

#include "common/tiles.glsl"

const float TURN    = 6.2831853;
const int   RIPPLES = 56;
const vec2  LENGTHS = vec2(3.0, 26.0);    // how many of the longest and of the shortest ripples lie across it
const float SPREAD  = 1.15;               // radians to each side of the current that they run
const float FLATTER = 0.35;               // how much less steep short ripples are than long ones, as a power of their length

// Streaks: how many there is room for along and across, how many of those there are, how long they are to each side of their middle, by the room
// each has, how broad, by the picture, and how much they bend.
const ivec2 STREAKS_LARGE = ivec2(5, 30), STREAKS_SMALL = ivec2(9, 74);
const vec2  STREAKS_LONG  = vec2(0.30, 0.95);
const vec2  STREAKS_BROAD = vec2(0.0048, 0.0030);
const float STREAKS_SHARE = 0.25;
const float STREAKS_BENT  = 0.10;
const float STREAKS_TIP   = 0.07;    // how much of its length the round tip takes
const float STREAKS_TRAIL = 1.3;     // how soon it thins out behind that: higher for a thinner tail
vec2 swirled(vec2 at) {
    return at + vec2(0.05, 0.030) * (vec2(smooth_(at, ivec2(4, 5), 21), smooth_(at, ivec2(4, 5), 22)) - 0.5)
              + vec2(0.02, 0.014) * (vec2(smooth_(at, ivec2(11, 13), 23), smooth_(at, ivec2(11, 13), 24)) - 0.5);
}

// Single long streaks.  Each has a round tip downstream, where it is broadest, and trails off to nothing upstream.  They lie in groups, with calm water
// between.
float streakAt(vec2 at, ivec2 cells, float broad, int salt) {
    at = mix(at, swirled(at), vec2(1.0, STREAKS_BENT));
    vec2  cell  = at * vec2(cells);
    ivec2 low   = ivec2(floor(cell));
    float group = smoothstep(0.30, 0.65, smooth_(at, ivec2(4, 9), salt + 3)), most = 0.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        ivec2 one    = low + ivec2(x, y);
        if (random(one, cells, salt + 2).x > STREAKS_SHARE) continue;
        vec2  middle = random(one, cells, salt), chance = random(one, cells, salt + 1);
        vec2  away   = cell - vec2(one) - middle;
        float along  = 0.5 + 0.5 * away.x / mix(STREAKS_LONG.x, STREAKS_LONG.y, chance.x);    // 0 at the end of the tail, 1 at the tip
        if (along <= 0.0 || along >= 1.0) continue;
        float tip    = min((1.0 - along) / STREAKS_TIP, 1.0);
        float thick  = pow(along, STREAKS_TRAIL) * sqrt(tip * (2.0 - tip));
        float across = abs(away.y) / float(cells.y) / (1.25 * broad * mix(0.55, 1.0, chance.y) * max(thick, 0.12));
        most = max(most, smoothstep(0.0, 0.6, along) * smoothstep(0.0, 0.5, tip) * (0.45 + 0.55 * chance.y) * exp(-4.0 * across * across));    // soft to both sides

    }
    return most * group;
}
void main() {
    ivec2 texel = ivec2(gl_GlobalInvocationID.xy);
    vec2  at    = (vec2(texel) + 0.5) / vec2(imageSize(current));

    // ---- Ripples ----
    // where they are pushed together they get steep, so crests are sharp and troughs broad
    vec2 slope = vec2(0.0);
    vec2 bent  = at + 0.020 * (vec2(smooth_(at, ivec2(5), 1), smooth_(at, ivec2(5), 2)) - 0.5);
    for (int i = 0; i < RIPPLES; i++) {
        vec2  chance = random(ivec2(i, 0), ivec2(RIPPLES), 11), other = random(ivec2(i, 1), ivec2(RIPPLES), 12);
        float many   = LENGTHS.x * pow(LENGTHS.y / LENGTHS.x, (float(i) + chance.x) / float(RIPPLES));
        float angle  = SPREAD * (2.0 * chance.y - 1.0);
        vec2  way    = round(many * vec2(cos(angle), sin(angle)));    // whole numbers, or it would not repeat
        float along  = TURN * (dot(way, bent) + other.x);
        slope += normalize(way + vec2(1e-4, 0.0)) * (cos(along) + 0.35 * cos(2.0 * along)) * pow(LENGTHS.x / many, FLATTER);
    }
    slope *= 1.7 / sqrt(float(RIPPLES));

    // ---- Streaks ----
    float streaks = max(streakAt(at, STREAKS_LARGE, STREAKS_BROAD.x, 41), 0.75 * streakAt(at, STREAKS_SMALL, STREAKS_BROAD.y, 43));

    // ---- Foam ----
    vec2  bend  = swirled(at);
    float large = border(bend, ivec2(4, 11), 31), middle = border(bend, ivec2(10, 25), 32), small = border(bend, ivec2(26, 59), 33);
    float lines = max(large * large, max(0.80 * middle * middle, 0.60 * small * small));
    float foam  = 0.55 * lines + 0.45 * (0.6 * smooth_(bend, ivec2(4, 15), 34) + 0.4 * smooth_(bend, ivec2(13, 41), 35));

    imageStore(current, texel, vec4(slope, streaks, clamp(foam, 0.0, 1.0)));
}