// A tree that is a copy of a shape.
struct Tree {
    vec4 place;    // camera-relative position of its foot, times its height
    vec4 turn;     // cosine and sine of its turn, both times its width; tone of its leaves; 1 and more: in 16 bits a
                   // number of its own, above them the layer of its bark
    vec4 share;    // xy: from and to which threshold of the dither it has the pixels; zw: how the ground rises along x and z
    vec4 lean;     // xy: metres over along x and z to a metre of height; z: how far its foot stands out from the slope;
                   // w: metres up over which it then turns upwards
};

const float ROOTS = 9.0;     // metres up to which a tree leans on the slope that it stands on
