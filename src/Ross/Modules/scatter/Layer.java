package Ross.Modules.scatter;

/**
 * A class of things strewn over the ground that are placed together and seen equally far, such as the largest rocks.
 * Best the constant of an enum: it is part of every {@link SquareKey}, and tells one kind of thing from another.
 */
public interface Layer {

    /** Metres from the camera out to which its things are drawn. */
    int reach();

    /** Side in metres of the squares they are placed in. */
    int tile();

    /** Metres across, about, of one of them. */
    double metres();
}
