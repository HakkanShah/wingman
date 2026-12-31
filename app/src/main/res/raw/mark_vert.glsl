attribute vec3 position;
attribute vec3 normal;
uniform mat4 view;
uniform mat4 turn;
varying vec3 at;
varying vec3 n;
void main() {
    vec4 p = turn * vec4(position / 256.0, 1.0);
    at = p.xyz;
    n = mat3(turn[0].xyz, turn[1].xyz, turn[2].xyz) * normal;
    gl_Position = view * p;
}
