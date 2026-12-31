precision highp float;
// Six lamps around the mark: where each stands, half its width and height as directions, and its light.
uniform vec3 lamp[6];
uniform vec3 across[6];
uniform vec3 up[6];
uniform vec3 light[6];
uniform vec3 color;
uniform vec3 room;
uniform float eye;
uniform float life;
varying vec3 at;
varying vec3 n;

void main() {
    vec3 normal = normalize(n);
    vec3 v = normalize(vec3(0.0, 0.0, eye) - at);
    vec3 r = reflect(-v, normal);
    // One round over the lamps gives the light that falls on it, the sharp mirror image and the hazy one.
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
        if (facing > 0.0) {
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
    vec3 c = color * fall * (1.0 - glance) + sharp * glance * 0.8 + haze * 0.035;
    c = mix(vec3(dot(c, vec3(0.3, 0.59, 0.11))) * 0.55, c, life);
    c = clamp(c * (2.51 * c + 0.03) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0);
    gl_FragColor = vec4(pow(c, vec3(1.0 / 2.2)), 1.0);
}
