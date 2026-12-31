precision mediump float;
// 0 only adds light to whatever is behind it. 1 covers it too, or nothing would be seen on a bright page.
uniform float cover;
varying vec2 p;
varying vec3 c;
void main() {
    float f = max(1.0 - dot(p, p), 0.0);
    vec3 l = c * f * f;
    gl_FragColor = vec4(l, min(max(l.r, max(l.g, l.b)), 1.0) * cover);
}
