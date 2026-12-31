precision highp float;
// The same six lamps as the mark has, see mark_frag.glsl.
uniform vec3 lamp[6];
uniform vec3 across[6];
uniform vec3 up[6];
uniform vec3 light[6];
uniform vec3 color;
uniform vec3 room;
uniform float eye;
uniform float life;
uniform float ground;
// How far the red has run over it, and how brightly its edge glows.
uniform float paint;
uniform float edge;
uniform float hot;
uniform float gloss;
uniform float cheek;
// 1 an eye, 2 its lid, 3 the open mouth, 4 the nose, 5 the tongue, 6 plain without a shine.
uniform float skin;
uniform vec2 look;
varying vec3 at;
varying vec3 n;
varying vec3 own;
varying vec2 k;

void main() {
    vec3 normal = normalize(n);
    vec3 v = normalize(vec3(0.0, 0.0, eye) - at);
    vec3 r = reflect(-v, normal);
    vec3 fall = room;
    vec3 sharp = room;
    vec3 haze = room;
    for (int i = 0; i < 6; i++) {
        float d2 = dot(lamp[i], lamp[i]);
        float a = length(across[i]);
        float b = length(up[i]);
        float size = 4.0 * a * b;
        fall += light[i] * (size / (d2 + size)) * max(dot(normal, lamp[i]) / sqrt(d2) * 0.8 + 0.2, 0.0) * 0.32;
        float facing = dot(r, lamp[i]);
        if (skin < 1.0 && facing > 0.0) {
            vec3 hit = r * d2 / facing - lamp[i];
            vec2 p = vec2(abs(dot(hit, across[i])) / (a * a), abs(dot(hit, up[i])) / (b * b));
            vec2 s = sqrt(d2) / vec2(a, b);
            vec2 one = 1.0 - smoothstep(1.0 - s * 0.05, 1.0 + s * 0.05, p);
            vec2 two = 1.0 - smoothstep(1.0 - s * 0.35, 1.0 + s * 0.35, p);
            sharp += light[i] * one.x * one.y;
            haze += light[i] * two.x * two.y;
        }
    }
    float glance = 0.04 + 0.96 * pow(1.0 - max(dot(normal, v), 0.0), 5.0);
    float shade = mix(1.0, k.y, ground);
    vec3 base = color;
    float rim = 0.0;
    if (paint < 50.0) {
        float s = k.x - paint;
        base = mix(color, vec3(1.0, 0.027, 0.005), smoothstep(-0.45, 0.45, s));
        rim = edge * exp(-s * s * 0.12);
    }
    if (cheek > 0.0) {
        vec2 b = (vec2(abs(own.x), own.y) - vec2(24.5, 1.0)) / vec2(6.5, 4.6);
        base = mix(base, base * vec3(1.0, 0.50, 0.44), cheek * exp(-dot(b, b) * 1.3) * step(0.0, own.z));
    }
    if (skin >= 1.0) { sharp = vec3(0.0); haze *= 0.15; }
    if (skin == 2.0) base *= mix(0.05, 1.0, smoothstep(0.10, 0.20, k.x));
    sharp *= gloss * (0.35 + 0.65 * shade);
    haze *= mix(0.35, 1.0, gloss) * shade;
    fall *= mix(shade, 1.0, shade * 0.25);
    vec3 c = base * fall * (1.0 - glance) + sharp * glance * 0.8 + haze * 0.035;
    if (skin == 1.0) {
        vec2 q = own.xy - look * vec2(0.10, 0.08);
        float d = length(q);
        vec3 iris = mix(vec3(0.030, 0.010, 0.006), vec3(0.34, 0.115, 0.04), 1.0 - smoothstep(-0.8, 0.25, q.y));
        c = mix(vec3(0.012, 0.005, 0.004), iris, smoothstep(0.40, 0.60, d) * (1.0 - smoothstep(0.72, 0.95, d)));
        float g = 1.0 - smoothstep(0.78, 1.0, length((q - vec2(0.27, 0.36)) / vec2(0.30, 0.29)));
        g = max(g, 0.75 * (1.0 - smoothstep(0.6, 1.0, length((q - vec2(-0.30, -0.34)) / 0.13))));
        g = max(g, 0.10 * (1.0 - smoothstep(0.2, 1.0, length((q - vec2(0.0, -0.62)) / vec2(0.5, 0.22)))));
        c = mix(c, vec3(2.2), g * step(0.0, own.z));
    } else if (skin == 3.0) {
        float t = 1.0 - smoothstep(0.86, 1.0, length((own.xy - vec2(0.0, -11.4)) / vec2(5.2, 4.9)));
        vec3 pink = vec3(0.92, 0.20, 0.21) * (1.0 - 0.35 * exp(-own.x * own.x * 1.6) * smoothstep(-13.0, -8.0, own.y));
        c = mix(vec3(0.085, 0.010, 0.012), pink * fall * 0.75, t) * mix(1.0, 0.45, smoothstep(-7.5, -2.5, own.y));
    } else if (skin == 4.0) {
        float g = 1.0 - smoothstep(0.15, 1.0, length((own.xy - vec2(-0.6, 10.1)) / vec2(2.6, 1.05)));
        c = vec3(0.030, 0.014, 0.014) * fall + vec3(0.55, 0.48, 0.48) * g * step(0.0, normal.z);
    } else if (skin == 5.0) {
        c = vec3(0.93, 0.205, 0.215) * fall * (1.0 - 0.30 * exp(-own.x * own.x * 1.9)) + vec3(0.35, 0.25, 0.25) * pow(max(dot(normal, normalize(vec3(-0.25, 0.55, 0.8))), 0.0), 26.0);
    }
    c += vec3(9.0, 2.2, 0.7) * rim + vec3(3.0, 0.7, 0.25) * hot * (0.25 + pow(1.0 - max(dot(normal, v), 0.0), 2.0) * 2.0);
    c = mix(vec3(dot(c, vec3(0.3, 0.59, 0.11))) * 0.55, c, life);
    c = clamp(c * (2.51 * c + 0.03) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0);
    gl_FragColor = vec4(pow(c, vec3(1.0 / 2.2)), 1.0);
}
