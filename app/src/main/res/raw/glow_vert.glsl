attribute vec3 position;
attribute vec2 on;
attribute vec3 tint;
uniform mat4 view;
varying vec2 p;
varying vec3 c;
void main() {
    p = on;
    c = tint;
    gl_Position = view * vec4(position, 1.0);
}
