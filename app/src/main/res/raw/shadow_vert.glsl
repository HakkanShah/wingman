attribute vec2 position;
uniform mat4 view;
// Where the middle is, how wide, how dark.
uniform highp vec4 spot;
varying vec2 u;
void main() {
    u = position;
    gl_Position = view * vec4(spot.x + position.x * spot.z, spot.y, position.y * spot.z * 0.8 - 4.0, 1.0);
}
