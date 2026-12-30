package Ross.Modules.weather;

/**
 * The air at one moment, the same for the whole world: what differs from place to place is in the {@link WeatherMap}, over
 * which these slide.
 *
 * @param seconds of the weather so far
 * @param windX   where the wind blows to, with {@code windZ} of length 1
 * @param wind    how hard: 0 still, 1 fresh
 * @param driftX  metres that the wind has carried the clouds so far, as is {@code driftZ}
 * @param cover   share of the sky under low clouds, 0 to 1
 * @param tall    how far those may tower up, 0 to 1
 * @param wisps   how much of the high sky has cirrus, 0 to 1
 * @param waves   and how much has rows of small ripples, 0 to 1
 */
public record Air(float seconds, float windX, float windZ, float wind, float driftX, float driftZ,
                  float cover, float tall, float wisps, float waves) { }
