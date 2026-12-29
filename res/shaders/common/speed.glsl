// How fast what a pixel shows moves by itself while the world stands still, such as water and leaves in the wind.  The picture keeps it in its
// alpha from the light pass on, as 1 and the metres a second, for temporal/fragment.glsl.  Up to 1 there is no such speed.

const float SPEED_SEA   = 8.0;     // metres a second, about as fast as its waves go
const float SPEED_RIVER = 2.0;

float alphaOfSpeed(float speed) { return 1.0 + speed; }
float speedOfAlpha(float alpha) { return max(alpha - 1.0, 0.0); }

// Of leaves and grass, on the whole: they tremble even without wind, see flutter of common/wind.glsl.  wind is uWind.z.
float speedInWind(float wind) { return 0.07 + 0.25 * wind; }
