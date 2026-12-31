precision mediump float;
varying vec2 p;
varying vec3 c;
void main() {
    float f = max(1.0 - dot(p, p), 0.0);
    // No alpha of its own: it is added to whatever is behind it.
    gl_FragColor = vec4(c * f * f, 0.0);
}
