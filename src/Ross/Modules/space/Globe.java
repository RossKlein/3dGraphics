package Ross.Modules.space;

import Ross.Modules.tree.V;

import java.util.EnumMap;
import java.util.Map;

/**
 * How a map of all directions is turned in the opening, that of a planet or that of the sky. All are unit vectors in space.
 *
 * @param pole   from the middle of the planet to its north pole, or to the place in the sky above that
 * @param middle to where the equator is at longitude 0, which in the sky is called right ascension
 * @param east   and at 90 degrees east
 */
public record Globe(V pole, V middle, V east) {

    /** Degrees north and east of the place that the camera flies at, to tune: the Amazon in the northwest of Brazil. */
    private static final double NORTH = -3, EAST = -65;

    /** To tune: which place of each lies right below the camera, and how many seconds after it was closest, or before that below 0. */
    private static final Map<Body, Globe> OF = new EnumMap<>(Map.of(
            Body.JUPITER, under(Body.JUPITER, -0.05, -19, -49),    // the Great Red Spot
            Body.MARS,    under(Body.MARS,     0.05, -10, -71),    // Valles Marineris
            Body.NEPTUNE, under(Body.NEPTUNE, -0.10, NeptunePainter.SPOT_NORTH, NeptunePainter.SPOT_EAST),
            Body.SUN,     under(Body.SUN,     -0.60,   0,  38),    // between two bright groups of spots
            Body.MOON,    under(Body.MOON,    -0.30,  10, -21),    // Copernicus, on the side that we know
            Body.EARTH,   under(Body.EARTH,    0, NORTH, EAST)));

    public static Globe of(Body body) { return OF.get(body); }

    /**
     * Degrees that the middle of the Milky Way is to the right of where the camera flies and above it, and that its band is turned by from lying
     * level, to tune. So the brightest of it is seen beside the planets, and it runs across the picture.
     */
    private static final double ASIDE = 20, ABOVE = 0, SLANTS = 35;

    /** The second whose view that goes by: between Jupiter and Mars. The camera turns away from it at Neptune. */
    private static final double SEEN_AT = (SpacePath.passes(Body.JUPITER) + SpacePath.passes(Body.MARS)) / 2;

    /** The sky, turned as it looks best and not as it truly is there. */
    public static final Globe SKY = withMilkyWay(SpacePath.ahead(SEEN_AT));

    private static Globe withMilkyWay(V ahead) {
        V      right  = ahead.cross(V.UP).unit(), up = right.cross(ahead);
        double aside  = Math.toRadians(ASIDE), above = Math.toRadians(ABOVE), slants = Math.toRadians(SLANTS);
        V      level  = ahead.times(Math.cos(aside)).plus(right, Math.sin(aside)), middle = level.times(Math.cos(above)).plus(up, Math.sin(above));
        V      across = middle.cross(up).unit(), top = across.cross(middle), pole = top.times(Math.cos(slants)).plus(across, Math.sin(slants));

        // The same two in the sky as the map has it, and what is square to both.
        V      mapMiddle = inSky(266.405, -28.936), mapPole = inSky(192.859, 27.128), mapSide = mapPole.cross(mapMiddle), side = pole.cross(middle);
        return new Globe(turned(new V(0, 0, 1), mapMiddle, mapSide, mapPole, middle, side, pole),
                turned(new V(1, 0, 0), mapMiddle, mapSide, mapPole, middle, side, pole),
                turned(new V(0, 1, 0), mapMiddle, mapSide, mapPole, middle, side, pole));
    }

    /** A place in the sky, with the pole along z: degrees east (right ascension) and north (declination). */
    private static V inSky(double east, double north) {
        double e = Math.toRadians(east), n = Math.toRadians(north);
        return new V(Math.cos(n) * Math.cos(e), Math.cos(n) * Math.sin(e), Math.sin(n));
    }

    /** Has {@code way} lie to the last three as it does to the first three, which are square to each other as those are. */
    private static V turned(V way, V a, V b, V c, V toA, V toB, V toC) {
        return toA.times(way.dot(a)).plus(toB, way.dot(b)).plus(toC, way.dot(c)).unit();
    }

    /** The camera is right above a place some seconds after it was closest to a body, with north at the top. */
    private static Globe under(Body body, double after, double degreesNorth, double degreesEast) {
        V      camera  = SpacePath.eye(SpacePath.passes(body) + after).minus(body.place()).unit();
        double lat     = Math.toRadians(degreesNorth), lon = Math.toRadians(degreesEast);
        V      north   = V.UP.plus(camera, -V.UP.dot(camera)).unit(), right = north.cross(camera);
        V      pole    = camera.times(Math.sin(lat)).plus(north, Math.cos(lat));
        V      equator = camera.times(Math.cos(lat)).plus(north, -Math.sin(lat));    // where it is right below or above that place
        return new Globe(pole, equator.times(Math.cos(lon)).plus(right, -Math.sin(lon)), equator.times(Math.sin(lon)).plus(right, Math.cos(lon)));
    }
}