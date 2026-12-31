// Two shapes in one: a0 is what it is, a1 what it melts into. ex: how its colours are divided, its shade, how far it bends.
attribute vec3 a0;
attribute vec3 n0;
attribute vec3 a1;
attribute vec3 n1;
attribute float mask;
attribute vec2 more;
uniform mat4 view;
uniform mat4 turn;
uniform float melt;
uniform float kind;
uniform float wave;
uniform float time;
uniform vec4 ear;
uniform vec4 limb;
varying vec3 at;
varying vec3 n;
varying vec3 own;
varying vec2 k;

void across(inout vec3 p, inout vec3 q, vec3 c, float a) {
    float s = sin(a), o = cos(a);
    p -= c; p.yz = vec2(o * p.y - s * p.z, s * p.y + o * p.z); p += c;
    q.yz = vec2(o * q.y - s * q.z, s * q.y + o * q.z);
}
void around(inout vec3 p, inout vec3 q, vec3 c, float a) {
    float s = sin(a), o = cos(a);
    p -= c; p.xz = vec2(o * p.x + s * p.z, o * p.z - s * p.x); p += c;
    q.xz = vec2(o * q.x + s * q.z, o * q.z - s * q.x);
}
void aside(inout vec3 p, inout vec3 q, vec3 c, float a) {
    float s = sin(a), o = cos(a);
    p -= c; p.xy = vec2(o * p.x - s * p.y, s * p.x + o * p.y); p += c;
    q.xy = vec2(o * q.x - s * q.y, s * q.x + o * q.y);
}

void main() {
    vec3 p = mix(a0, a1, melt) / 256.0;
    vec3 q = normalize(mix(n0, n1, melt));
    own = a0 / 256.0;
    float b = more.y * 3.0;
    if (kind == 1.0) { aside(p, q, vec3(-27.0, 37.0, -2.0), -ear.x * b); across(p, q, vec3(-27.0, 37.0, -2.0), ear.z * b); }
    else if (kind == 2.0) { aside(p, q, vec3(27.0, 37.0, -2.0), ear.y * b); across(p, q, vec3(27.0, 37.0, -2.0), ear.z * b); }
    else if (kind == 3.0) { across(p, q, vec3(0.0, -38.0, -24.0), limb.y * b); around(p, q, vec3(0.0, -38.0, -24.0), limb.x * b); }
    else if (kind == 4.0) { across(p, q, vec3(9.5, -25.0, 7.0), -limb.w * b); aside(p, q, vec3(9.5, -25.0, 7.0), limb.w * 0.42 * b); }
    if (wave > 0.0) {
        // Molten: ripples run over it.
        float f = sin(p.y * 0.16 + time * 13.0) + sin(p.x * 0.13 - time * 11.0 + p.z * 0.12);
        p += q * f * wave;
        q = normalize(q + wave * 0.09 * vec3(cos(p.x * 0.13 - time * 11.0 + p.z * 0.12), cos(p.y * 0.16 + time * 13.0), 0.0));
    }
    vec4 w = turn * vec4(p, 1.0);
    at = w.xyz;
    n = mat3(turn[0].xyz, turn[1].xyz, turn[2].xyz) * q;
    k = vec2(mask * 31.99902, more.x);
    gl_Position = view * w;
}
