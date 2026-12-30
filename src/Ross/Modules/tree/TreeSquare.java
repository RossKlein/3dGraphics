package Ross.Modules.tree;

import Ross.Modules.scatter.Layer;
import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.texture.Noise;

import java.util.Arrays;

/**
 * The trees that stand in one square. The scale in {@link #place} is that of the height.
 *
 * @param kind which of {@link Stand#SHAPES}
 * @param look {@link #LOOK} words per tree: its turn, how many times as wide as its shape it is as a float, the tone of its leaves as
 *             {@link Species#tone} has it, metres that the ground under it rises to a metre along x and along z as floats, a number of its
 *             own, 0 to 65,535, and as floats how it leans and how its trunk bends, see {@link Builder#add}
 */
public record TreeSquare(SquareKey key, short[] kind, float[] place, int[] look, float[] radius, float minY, float maxY)
        implements Square {

    public static final int LOOK = 11;
    public static final int WIDE = 2, TONE = 3, RISE_X = 4, RISE_Z = 5, NUMBER = 6, LEAN_X = 7, LEAN_Z = 8, BEND = 9, STRAIGHT = 10;

    /** All trees are placed and seen alike. */
    public enum Trees implements Layer {
        TREES;

        /** Along the ground, from high up, where the haze hides that they end. */
        @Override public int    reach()  { return 4000; }
        @Override public int    tile()   { return 128; }
        @Override public double metres() { return 60; }

        /** Metres along the ground to which they are drawn from low down, and metres above the sea between which that grows to {@link #reach}. */
        private static final float FROM_BELOW = 2400, LOW = 500, HIGH = 1500;

        /**
         * Metres along the ground to which they are drawn. Low down trees near by take most of the time and hide those far off; higher up there
         * is time for more.
         *
         * @param height of the camera above the sea, in metres
         */
        public float seen(float height) { return FROM_BELOW + (reach() - FROM_BELOW) * Noise.smooth(LOW, HIGH, height); }
    }

    @Override public int words() { return LOOK; }

    /** Cosine of the turn about the trunk, from the packed quaternion, and {@link #sin} its sine. */
    public float cos(int i) {
        float y = (look[i * LOOK] >> 16) / 32767f;
        return 1 - 2 * y * y;
    }

    public float sin(int i) { return 2 * (look[i * LOOK] >> 16) / 32767f * ((look[i * LOOK + 1] >> 16) / 32767f); }

    /** Where its foot is in the world. */
    public V foot(int i) {
        int at = i * PLACE;
        return new V(key.minX() + place[at], place[at + 1], key.minZ() + place[at + 2]);
    }

    /** Its own number as the wind has it, 0 to 1. */
    public double own(int i) { return (look[i * LOOK + NUMBER] & 255) / 255.0; }

    /**
     * Where something on it is without the wind, metres from its foot, as {@code tree/vertex.glsl} has it. Only for what is well above its roots.
     *
     * @param at metres from the foot before it is turned and stretched
     */
    public V placed(int i, V at) {
        double wide = number(i, WIDE), cos = cos(i) * wide, sin = sin(i) * wide, up = at.y() * place[i * PLACE + 3];
        double straight = number(i, STRAIGHT), bowed = number(i, BEND) * straight * (1 - Math.exp(-up / straight));
        return new V(cos * at.x() + sin * at.z() + number(i, LEAN_X) * up - number(i, RISE_X) * bowed, up,
                     -sin * at.x() + cos * at.z() + number(i, LEAN_Z) * up - number(i, RISE_Z) * bowed);
    }

    private double number(int i, int word) { return Float.intBitsToFloat(look[i * LOOK + word]); }

    /** Puts one together. */
    public static final class Builder {
        private final SquareKey key;
        private short[] kind   = new short[32];
        private float[] place  = new float[32 * PLACE], radius = new float[32];
        private int[]   look   = new int[32 * LOOK];
        private int     count;
        private float   minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;

        public Builder(SquareKey key) { this.key = key; }

        /**
         * @param x     of its foot in the world, as are {@code y} and {@code z}
         * @param turn  radians
         * @param tone  of its leaves, see {@link Species#tone}
         * @param riseX metres that the ground rises to a metre along x, and {@code riseZ} along z
         * @param leanX metres that it leans over along x to a metre of its height, and {@code leanZ} along z
         * @param bend  how far the foot of its trunk stands out from the slope, 0 for straight up to 1 for square to it
         * @param straight metres up over which it then turns upwards
         */
        public void add(int shape, double x, double y, double z, double turn, double wide, double tall, int tone,
                        double riseX, double riseZ, double leanX, double leanZ, double bend, double straight, int number) {
            if (count == kind.length) {
                kind   = Arrays.copyOf(kind, 2 * count);
                place  = Arrays.copyOf(place, 2 * count * PLACE);
                radius = Arrays.copyOf(radius, 2 * count);
                look   = Arrays.copyOf(look, 2 * count * LOOK);
            }
            Stand.Shape of = Stand.SHAPES.get(shape);
            kind[count] = (short) shape;
            int at = count * PLACE, to = count * LOOK;
            place[at]     = (float) (x - key.minX());
            place[at + 1] = (float) y;
            place[at + 2] = (float) (z - key.minZ());
            place[at + 3] = (float) tall;
            look[to]          = (short) Math.round(32767 * Math.sin(turn / 2)) << 16;
            look[to + 1]      = (short) Math.round(32767 * Math.cos(turn / 2)) << 16;
            look[to + WIDE]   = Float.floatToIntBits((float) wide);
            look[to + TONE]   = tone;
            look[to + RISE_X] = Float.floatToIntBits((float) riseX);
            look[to + RISE_Z] = Float.floatToIntBits((float) riseZ);
            look[to + NUMBER] = number & 0xFFFF;
            look[to + LEAN_X] = Float.floatToIntBits((float) leanX);
            look[to + LEAN_Z] = Float.floatToIntBits((float) leanZ);
            look[to + BEND]   = Float.floatToIntBits((float) bend);
            look[to + STRAIGHT] = Float.floatToIntBits((float) straight);
            double high = 1.3 * of.height() * tall;
            radius[count++] = (float) Math.hypot(high, 1.6 * of.radius() * wide);
            minY = Math.min(minY, (float) (y - 8 * tall));
            maxY = Math.max(maxY, (float) (y + high));
        }

        public TreeSquare square() {
            if (count == 0) minY = maxY = 0;
            return new TreeSquare(key, Arrays.copyOf(kind, count), Arrays.copyOf(place, count * PLACE), Arrays.copyOf(look, count * LOOK),
                    Arrays.copyOf(radius, count), minY, maxY);
        }
    }
}