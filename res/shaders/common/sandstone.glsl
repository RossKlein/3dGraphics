// The colours of rock, shared so that the ground between rocks matches them.  All rock is sandstone, of two kinds:
//   red    pale cream and grey, with some ochre beds, here and there a faint red one, and streaks that water has left.
//          Its light and shaded colours are after the painted walls of Chiribiquete.
//   white  nearly one even colour, a warm white with a breath of rose along some beds.
// Needs common/rock.glsl.
//
// All of it follows from the place in the world and not from a texture, so that a bed runs on from the ground into the
// rocks before it and nothing repeats over a whole mountain.

const vec3  SAND_CREAM = vec3(0.920, 0.865, 0.750);
const vec3  SAND_PALE  = vec3(0.825, 0.775, 0.680);    // most of it
const vec3  SAND_GREY  = vec3(0.690, 0.670, 0.620);    // old faces
const vec3  SAND_ROSE  = vec3(0.735, 0.620, 0.580);    // what lies level
const vec3  SAND_OCHRE = vec3(0.820, 0.660, 0.460);
const vec3  SAND_RUST  = vec3(0.660, 0.390, 0.305);    // thin streaks along the beds and down walls, and a faint tint
const vec3  SAND_BROWN = vec3(0.440, 0.385, 0.335);    // where water runs down

const float SAND_RED   = 0.75;    // how red the thin streaks are
const float SAND_TINT  = 0.25;    // how red whole beds are where the rock is fresh
const vec2  SAND_RARE  = vec2(0.48, 0.66);    // how fresh the rock is where streaks begin, and are whole: higher is fewer
const float SAND_LEVEL = 0.40;    // how rosy level ground is
const float SAND_RUNS  = 0.50;    // how strong the dark streaks down a wall are
const float SAND_WET   = 0.08;    // how much darker it is in humid places
const float SAND_TORN  = 1.6;     // how far the texture tears the edges of all these

const vec3  WHITE_LIGHT = vec3(0.930, 0.865, 0.780);
const vec3  WHITE_ROSE  = vec3(0.880, 0.735, 0.630);   // the beds that are a little red

const float STONE_OWN   = 0.04;   // how far one rock is lighter or darker than the next

vec3 redSandstone(vec3 world, float steep, float tone, float away) {
    float torn = SAND_TORN * tone;
    // Beds: nearly level, each running a few hundred metres before it thins out.
    float thick = rockNoiseAt(world * vec3(0.006, 0.13, 0.006), ivec3(0));
    float thin  = rockNoiseAt(world * vec3(0.012, 0.61, 0.012) + 40.0, ivec3(0));
    thin = mix(thin, 0.5, smoothstep(500.0, 1500.0, away));      // finer than a pixel from there on
    float bed   = 0.6 * thick + 0.4 * thin + torn;

    vec3 colour = mix(SAND_PALE, SAND_CREAM, smoothstep(0.50, 0.80, bed));
    colour = mix(colour, SAND_OCHRE, 0.6 * (1.0 - smoothstep(0.22, 0.46, bed)));

    // Old faces have gone grey, and where rock broke off not long ago the colours are fresh.
    float fresh = rockNoiseAt(world * vec3(0.021, 0.030, 0.021) + 90.0, ivec3(0)) + 0.8 * torn;
    float tint  = smoothstep(0.45, 0.80, fresh) * smoothstep(0.50, 0.78, 0.75 * thin + 0.25 * thick + torn);
    // A thin line where one bed gives way to the next, torn less than the rest or it would fall to crumbs.
    float line  = abs(0.65 * thick + 0.35 * thin + 0.5 * torn - 0.47);
    float red   = smoothstep(SAND_RARE.x, SAND_RARE.y, fresh - 0.5 * torn) * (1.0 - smoothstep(0.012, 0.045, line));
    float dark  = 0.0;

    // Streaks down a wall: narrow across it and long, some of them rust and some dark.
    if (steep > 0.0) {
        float run  = rockNoiseAt(world * vec3(0.43, 0.022, 0.43) + 17.0, ivec3(0));
        float wide = rockNoiseAt(world * vec3(0.11, 0.013, 0.11) + 63.0, ivec3(0));
        float down = 0.55 * run + 0.45 * wide + 0.6 * torn;
        red  = max(red, 0.7 * smoothstep(0.66, 0.84, down) * smoothstep(0.35, 0.65, fresh));
        dark = 1.0 - smoothstep(0.20, 0.44, down);
    }
    colour = mix(colour, SAND_GREY, 0.65 * (1.0 - smoothstep(0.25, 0.65, fresh)));
    colour = mix(colour, SAND_ROSE, SAND_LEVEL * (1.0 - steep));
    colour = mix(colour, SAND_RUST, max(SAND_TINT * tint, SAND_RED * red) * mix(0.3, 1.0, steep));
    return mix(colour, SAND_BROWN, SAND_RUNS * steep * dark);
}

vec3 whiteSandstone(vec3 world, float tone, float away) {
    float thick = rockNoiseAt(world * vec3(0.005, 0.10, 0.005) + 130.0, ivec3(0));
    float thin  = rockNoiseAt(world * vec3(0.012, 0.50, 0.012) + 170.0, ivec3(0));
    thin = mix(thin, 0.5, smoothstep(500.0, 1500.0, away));
    return mix(WHITE_LIGHT, WHITE_ROSE, smoothstep(0.30, 0.80, 0.65 * thick + 0.35 * thin + SAND_TORN * tone));
}

// world: metres, y above sea level.  steep: 0 for level ground to 1 for a wall.  tone: of the texture, about 0.
// own: -1 to 1, the rock's own difference, 0 for the ground.  damp: of the climate, 0 to 1.  away: metres from the camera.
// white: 0 for red to 1, between them where one gives way to the other.
vec3 sandstoneColour(float white, vec3 world, float steep, float tone, float own, float damp, float away) {
    vec3 colour = vec3(0.0);
    if (white < 1.0) colour += (1.0 - white) * redSandstone(world, steep, tone, away);
    if (white > 0.0) colour += white * whiteSandstone(world, tone, away);
    return colour * (1.0 + STONE_OWN * own) * (1.0 - SAND_WET * smoothstep(0.35, 0.6, damp));
}