// The waves that come in to the shore.  Those of common/waves.glsl know nothing of a coast; these follow the distance to it, so they always run
// towards land, but past small islands near it, and only where they come over open water, see SwellPass.  As it gets shallow they get shorter, higher and steeper, their tops lean over and fall, and what is left runs up the beach.
// Needs common/frame.glsl and common/cellnoise.glsl.  Defines supplied by SeaShader: TURN.
//
// Each wave has a number.  Its phase is whole at its crest, and grows with the distance from the shore and with time.

uniform float swellSeconds;    // 0 to TURN, after which all begins again but the rare big ones
uniform float swellTurns;      // how often it has

// ---- Settings.  Where one has two numbers for coasts, the first is for flat ones, the second for the roughest, by high land -----------------

// Speed and timing
const float SPEED_FAR_OUT     = 14.0;     // metres a second
const float SPEED_AT_SHORE    = 28.0;     // and at the beach
const float SPEEDS_UP_WITHIN  = 220.0;    // metres from the beach: within about these they gain most of that
const float WAVES_PER_LOOP    = 14.0;     // whole number; so many come in 256 seconds
const float SECONDS_BETWEEN   = 256.0 / WAVES_PER_LOOP;    // on average
const vec3  UNEVEN_TIMING     = vec3(0.22, 0.20, 0.16);    // how unevenly they come, by three swings of different length; 0 is like a clock

// Height
const vec2  HEIGHT_FLAT_COAST = vec2(1.10, 2.90);    // metres, in no wind and in a fresh one
const float HEIGHT_ROUGH_COAST = 20.0;               // times that at the roughest coast
const float BIG_WAVE_HEIGHT   = 4.0;                 // times that for the rare big wave at a flat coast
const float BIG_WAVE_ONE_IN   = 12.0;                // one wave in so many can be big
const vec2  BIG_WAVE_PART     = vec2(0.56, 0.70);    // and is so along part of its crest, about a quarter; higher numbers: less of it
const vec2  HEIGHT_BY_WAVE    = vec2(0.40, 1.30);    // times the height: the lowest and the highest wave
const vec2  HEIGHT_ALONG_CREST = vec2(0.55, 1.25);   // times the height: the lowest and the highest parts of one crest
const vec2  HEIGHT_BY_WIND_SIDE = vec2(0.70, 1.10);  // times the height: where the wind blows off the land, and on to it
const float HEIGHT_PER_DEPTH  = 1.00;                // no wave is higher than the water is deep, times this
const float GROWS_IN_SHALLOWS = 0.30;                // this share higher once it is shallow
const vec3  LOWER_IN_DEEP     = vec3(14.0, 50.0, 0.25);    // from the first to the second depth, metres, only the third is left of the height

// On the beach
const vec2  RUN_UP            = vec2(0.57, 2.20);    // metres above the still sea that water runs up the beach: flat, rough
const vec2  PULL_BACK         = vec2(1.10, 5.50);    // metres below the still sea that it falls between two waves: flat, rough
const vec2  PULL_BACK_DEPTH   = vec2(1.0, 4.5);      // times that, the depth of water up to which it does so in full, and no more
const float PULL_BACK_FOAM    = 3.0;                 // times that, the metres that it takes foam out with it

// Shape and breaking
const vec2  STEEPENS_AT       = vec2(0.14, 0.62);    // height by depth at which a wave begins to get steep, and at which it is steepest
const vec2  BREAKS_AT         = vec2(0.45, 0.85);    // and at which it begins to break, and breaks all over
const vec3  CREST_NARROW      = vec3(1.6, 34.0, 170.0);    // how narrow a crest is: before it gets steep; when steep and 9 m high; when steep and 2 m high
const float LEAN_FORWARD      = 1.55;                // how far the top is thrown forward, times the height; from about 1.3 on it hangs over
const float LEAN_MOST         = 23.0;                // metres, no more than this
const float FOAM_SECONDS      = 5.0;                 // until a third of the foam behind a wave is left
const float SMALL_WAVE_HEIGHT = 0.18;                // of the small waves between, times HEIGHT_FLAT_COAST
const float SMALL_WAVE_SECONDS = 256.0 / 29.0;       // from one to the next
const float SMALL_WAVE_APART  = 0.48;                // times the way between two big ones

// Where they are, and what is left there of the waves of the open sea, for each of their four sizes
const vec2  SHORE_WAVES_WITHIN = vec2(260.0, 700.0); // metres from the shore: up to the first all is theirs, from the second on nothing
const vec4  OPEN_SEA_LEFT_FLAT  = vec4(0.12, 0.22, 0.60, 0.90);
const vec4  OPEN_SEA_LEFT_ROUGH = vec4(0.60, 0.95, 1.00, 1.00);
const float OPEN_SEA_EXTRA_FOAM = 0.45;              // this share more of its foam at rough coasts
const vec2  OPEN_WATER_NEEDED = vec2(0.30, 0.75);    // share of open water before a shore for any of these waves, and for all
const vec2  CLEAR_WAY_NEEDED  = vec2(0.20, 0.60);    // the same for how clear it is which way the shore lies

const float APART_FAR_OUT  = SPEED_FAR_OUT * SECONDS_BETWEEN;     // metres between two waves
const float APART_AT_SHORE = SPEED_AT_SHORE * SECONDS_BETWEEN;
const float CREST_UNIT     = 190.0;    // CREST_NARROW is meant for waves that are so many metres apart
// What the waves are at a place that does not change with time.
struct Coast {
    float sea;       // metres from the land that they run towards, below 0 on it
    vec2  out_;      // which way they come from
    float depth;     // metres of still water
    float share;     // 0 to 1: how much of the waves of the wind is gone here
    float open;      // 0 to 1: how much there is of these instead: none in the lee of an island
    float rough;     // 0 to 1, see roughness
};

struct Breaker {
    float rise;      // metres above the still sea
    float forward;   // metres towards the shore
    vec2  steep;     // how both change with each metre away from it
    float foam;      // 0 to 1
    float thin;      // 0 to 1: how much of a thin top it is, which light comes through
};

// How many waves there are between the shore and a place.
float wavesTo(float sea) {
    if (sea <= 0.0) return sea / APART_AT_SHORE;
    return SPEEDS_UP_WITHIN / APART_FAR_OUT * log((APART_FAR_OUT * exp(min(sea, 2000.0) / SPEEDS_UP_WITHIN) + APART_AT_SHORE - APART_FAR_OUT) / APART_AT_SHORE);
}

float waveLong(float sea) {
    return mix(APART_FAR_OUT, APART_AT_SHORE, exp(-max(sea, 0.0) / SPEEDS_UP_WITHIN));
}

float coastShare(float sea, float far) {
    return (1.0 - smoothstep(SHORE_WAVES_WITHIN.x, SHORE_WAVES_WITHIN.y, sea)) * smoothstep(-130.0, -50.0, sea) * (1.0 - smoothstep(3000.0, 3800.0, far));
}

// Lets the waves come unevenly.  x: the phase after that, which still only grows; y: how much faster than before.
vec2 unevenly(float phase) {
    const vec3 often = vec3(2.0, 3.0, 5.0) * 6.2831853 / WAVES_PER_LOOP;
    vec3 at = often * phase + vec3(0.7, 2.9, 5.1);
    return vec2(phase + dot(UNEVEN_TIMING / often, sin(at)), 1.0 + dot(UNEVEN_TIMING, cos(at)));
}

// How high a wave is along its crest: parts of it are high and others hardly there, and no wave is like the last.
float highOf(float number, vec2 rest, Coast coast) {
    float which = mod(number + 0.5, WAVES_PER_LOOP) - 0.5;
    float along = noise(rest + vec2(613.0, 287.0) * which, 170.0, 83u).x;
    float set   = mix(HEIGHT_BY_WAVE.x, HEIGHT_BY_WAVE.y, fract(0.31 + 0.6180340 * floor(which + 0.5)));
    float ever  = mod(floor(number + 0.5) + WAVES_PER_LOOP * swellTurns, WAVES_PER_LOOP * 42.0);
    float big   = step(fract(0.77 + 0.6180340 * ever * 7.0), 1.0 / BIG_WAVE_ONE_IN)
                * smoothstep(BIG_WAVE_PART.x, BIG_WAVE_PART.y, noise(rest + vec2(331.0, 817.0) * mod(ever, 64.0), 1100.0, 86u).x);
    float wind  = mix(HEIGHT_BY_WIND_SIDE.x, HEIGHT_BY_WIND_SIDE.y, 0.5 - 0.5 * dot(coast.out_, uWind.xy));
    return mix(HEIGHT_FLAT_COAST.x, HEIGHT_FLAT_COAST.y, clamp(uWind.z, 0.0, 1.2)) * wind * set * mix(HEIGHT_ALONG_CREST.x, HEIGHT_ALONG_CREST.y, smoothstep(0.2, 0.8, along)) * coast.share * coast.open * mix(mix(1.0, BIG_WAVE_HEIGHT, big), HEIGHT_ROUGH_COAST, coast.rough)
         * mix(1.0, LOWER_IN_DEEP.z, smoothstep(LOWER_IN_DEEP.x, LOWER_IN_DEEP.y, coast.depth));
}

// x: how high it gets in this depth, y: 0 to 1 how steep it is, z: how much it breaks
vec3 shallow(float high, float depth, float rough) {
    float wet   = max(depth, 0.0);
    float grown = high * (1.0 + GROWS_IN_SHALLOWS * (1.0 - smoothstep(4.0, 26.0, wet)));
    float ratio = grown / max(wet, 0.05);
    float most  = HEIGHT_PER_DEPTH * wet + mix(RUN_UP.x * min(high / 1.5, 2.5), RUN_UP.y * min(high / 6.0, 1.0), rough);
    float a = grown * grown, b = most * most;
    return vec3(grown * most / sqrt(sqrt(a * a + b * b) + 1e-8), smoothstep(STEEPENS_AT.x, STEEPENS_AT.y, ratio), smoothstep(BREAKS_AT.x, BREAKS_AT.y, ratio));
}

// x: metres up, y: metres forward, z: how much of the height, at x of a wave from its crest, below 0 before it.  most is how sharp it may be.
vec3 shapeOf(vec3 wave, float depth, float x, float lean, float most, float long_) {
    float beach = 1.0 - smoothstep(0.5, 3.0, depth);
    float unit  = long_ / CREST_UNIT * long_ / CREST_UNIT;
    float sharp = min(unit * mix(CREST_NARROW.x, mix(CREST_NARROW.z, CREST_NARROW.y, smoothstep(2.0, 9.0, wave.x)), wave.y * wave.y), most);
    float from  = x < 0.0 ? -x * mix(1.0, 1.8, wave.y) : x;
    float side  = x < 0.0 ? sharp : mix(sharp, 1.6 * unit, max(beach, 0.35 * wave.z));
    float c     = cos(3.14159265 * min(from, 0.5));
    float part  = pow(c * c, side);
    float over  = min(LEAN_FORWARD * wave.x, LEAN_MOST) * lean * wave.y * mix(1.0, 0.35, beach);
    return vec3(wave.x * part, over * part * part, part);
}

// lean is 1 where the top may hang over; wide is how many metres the asker covers.
Breaker breakerAt(vec2 rest, Coast coast, float lean, float wide) {
    Breaker b = Breaker(0.0, 0.0, vec2(0.0), 0.0, 0.0);
    if (coast.share * coast.open <= 0.002) return b;

    // metres that crests are bent by, as waves
    float bend  = (250.0 * (noise(rest, 420.0, 81u).x - 0.5) + 57.0 * (noise(rest, 95.0, 82u).x - 0.5)
                   + (11.0 + 19.0 * coast.rough) * (noise(rest, 34.0, 85u).x - 0.5)) / waveLong(coast.sea);
    float to    = wavesTo(coast.sea);
    vec2  even  = unevenly(to + bend + swellSeconds / SECONDS_BETWEEN);
    float phase = even.x, long_ = waveLong(coast.sea) / even.y, period = SECONDS_BETWEEN / even.y;
    float most  = max(0.095 * long_ / max(wide, 0.01), 1.0);    // no narrower than the asker can show
    most *= most;
    float mine  = floor(phase + 0.5), x = phase - mine;

    vec3  wave = shallow(highOf(mine, rest, coast), coast.depth, coast.rough);
    vec3  here = shapeOf(wave, coast.depth, x, lean, most, long_);
    float step_ = max(0.12, 0.5 * wide) / long_;
    vec3  before = shapeOf(wave, coast.depth, x - step_, lean, most, long_), after = shapeOf(wave, coast.depth, x + step_, lean, most, long_);
    b.rise    = here.x;
    b.forward = here.y;
    b.steep   = (after.xy - before.xy) / (2.0 * step_ * long_);
    b.thin    = smoothstep(0.35, 1.0, here.z) * wave.y;

    // Between two waves the water runs back and bares the sand, slowly at first; the next one brings it back at once.  The same for every wave,
    // or there would be a step where one gives way to the next
    float gone  = fract(phase), draws = mix(PULL_BACK.x, PULL_BACK.y, coast.rough);
    float drawn = smoothstep(0.22, 0.80, gone) * (1.0 - smoothstep(0.86, 1.0, gone)) * (1.0 - smoothstep(PULL_BACK_DEPTH.x * draws, PULL_BACK_DEPTH.y * draws, coast.depth))
                * draws * min(coast.share * coast.open, 1.0);
    b.rise    -= drawn;
    b.forward -= PULL_BACK_FOAM * drawn;

    // Foam: on the front of what breaks, and left lying behind it until the next one comes
    float front = x < 0.0 ? smoothstep(0.30, 0.85, here.z) : 1.0;
    float lip   = smoothstep(0.90, 1.0, here.z) * smoothstep(0.45, 1.0, wave.y) * 0.6;
    float last  = wave.z;
    float since = x * period;
    if (x < 0.0) {
        last   = shallow(highOf(mine - 1.0, rest, coast), coast.depth, coast.rough).z;
        since += period;
    }
    b.foam = max(max(x < 0.0 ? wave.z * front : 0.0, lip), last * exp(-since / FOAM_SECONDS)) * min(4.0 * coast.share * coast.open, 1.0);

    // The smaller ones between
    float turn  = 6.2831853 * (to / SMALL_WAVE_APART + 1.3 * noise(rest, 130.0, 84u).x + swellSeconds / SMALL_WAVE_SECONDS);
    float small = min(SMALL_WAVE_HEIGHT * HEIGHT_FLAT_COAST.y * mix(1.0, 4.0, coast.rough) * (0.4 + 0.6 * uWind.z), 0.22 * max(coast.depth, 0.0)) * coast.share * coast.open
                * mix(1.0, LOWER_IN_DEEP.z, smoothstep(LOWER_IN_DEEP.x, LOWER_IN_DEEP.y, coast.depth));
    b.rise    += small * sin(turn);
    b.steep.x += small * cos(turn) * 6.2831853 / (SMALL_WAVE_APART * waveLong(coast.sea));
    return b;
}