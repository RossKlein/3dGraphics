#version 460 core

// The brightness of a finished picture on a few pixels, for measure.glsl.

in  vec2 uv;
out float brightness;

layout(binding = 0) uniform sampler2D uPicture;

const int TAPS = 4;    // to each side of a pixel, each the mean of four pixels of the picture

void main() {
    vec2  size = fwidth(uv);
    float sum  = 0.0;
    for (int y = 0; y < TAPS; y++) {
        for (int x = 0; x < TAPS; x++) {
            vec2 at = uv + ((vec2(x, y) + 0.5) / float(TAPS) - 0.5) * size;
            // What is beyond white counts as white, or a little sun would close the eye.
            sum += dot(min(textureLod(uPicture, at, 0.0).rgb, 1.0), vec3(0.299, 0.587, 0.114));
        }
    }
    brightness = sum / float(TAPS * TAPS);
}