precision mediump float;
uniform highp vec4 spot;
varying vec2 u;
void main() {
    float d = max(1.0 - dot(u, u), 0.0);
    gl_FragColor = vec4(0.0, 0.0, 0.0, spot.w * d * d);
}
