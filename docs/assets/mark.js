/*
 * The W in 3D, with the shape, lamps and light of the app (MarkView.kt). Used by the page and by the video.
 * draw() takes a pose from Mark3D.pose(), and a place: its middle and how tall the picture around it is, in pixels.
 * In place of a pose it takes the puppy of puppy.js.
 */
(() => {
  const EYE = 310, TALL = 150, NEAR = 100, FAR = 1300, SIZE = 8;
  const MARK_V = `attribute vec3 position;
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
}`;
  const MARK_F = `precision highp float;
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
}`;
  const GLOW_V = `attribute vec3 position;
attribute vec2 on;
attribute vec3 tint;
uniform mat4 view;
varying vec2 p;
varying vec3 c;
void main() {
    p = on;
    c = tint;
    gl_Position = view * vec4(position, 1.0);
}`;
  const GLOW_F = `precision mediump float;
// 0 only adds light to whatever is behind it. 1 covers it too, or nothing would be seen on a bright page.
uniform float cover;
varying vec2 p;
varying vec3 c;
void main() {
    float f = max(1.0 - dot(p, p), 0.0);
    vec3 l = c * f * f;
    gl_FragColor = vec4(l, min(max(l.r, max(l.g, l.b)), 1.0) * cover);
}`;
  const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]], unit = a => { const l = Math.hypot(...a); return a.map(x => x / l); };
  const times = (a, b) => { const o = new Float32Array(16); for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++) for (let k = 0; k < 4; k++) o[c * 4 + r] += a[k * 4 + r] * b[c * 4 + k]; return o; };
  const move = (x, y, z) => new Float32Array([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1]), scale = (x, y, z) => new Float32Array([x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1]);
  const rx = a => { const c = Math.cos(a), s = Math.sin(a); return new Float32Array([1, 0, 0, 0, 0, c, s, 0, 0, -s, c, 0, 0, 0, 0, 1]); }, ry = a => { const c = Math.cos(a), s = Math.sin(a); return new Float32Array([c, 0, -s, 0, 0, 1, 0, 0, s, 0, c, 0, 0, 0, 0, 1]); }, rz = a => { const c = Math.cos(a), s = Math.sin(a); return new Float32Array([c, s, 0, 0, -s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]); };

  /** Soft strokes of light, as flat pieces that face the viewer. */
  class Glow {
    constructor(max = 420) { this.max = max; this.corners = new Float32Array(max * 4 * SIZE); this.pieces = 0; }
    clear() { this.pieces = 0; }
    corner(k, x, y, z, u, v, c, b) { this.corners.set([x, y, z, u, v, c[0] * b, c[1] * b, c[2] * b], (this.pieces * 4 + k) * SIZE); }
    dot(x, y, z, r, c, b) { if (this.pieces === this.max || b < .008) return; [[-1, 1], [1, 1], [1, -1], [-1, -1]].forEach(([u, v], k) => this.corner(k, x + u * r, y + v * r, z, u, v, c, b)); this.pieces++; }
    /** ends: 1 is soft at both ends, 0 joins with the next piece. */
    piece(a, b, wa, wb, ends, c, bright) {
      if (this.pieces === this.max || bright < .008) return;
      const ka = EYE / (EYE - a[2]), kb = EYE / (EYE - b[2]); let dx = a[0] * ka - b[0] * kb, dy = a[1] * ka - b[1] * kb; const l = Math.hypot(dx, dy); if (l < .01) { dx = 0; dy = 1; } else { dx /= l; dy /= l; }
      this.corner(0, a[0] - dy * wa, a[1] + dx * wa, a[2], -1, ends, c, bright); this.corner(1, a[0] + dy * wa, a[1] - dx * wa, a[2], 1, ends, c, bright);
      this.corner(2, b[0] + dy * wb, b[1] - dx * wb, b[2], 1, -ends, c, bright); this.corner(3, b[0] - dy * wb, b[1] + dx * wb, b[2], -1, -ends, c, bright); this.pieces++;
    }
  }

  class Mark3D {
    constructor(canvas, mesh) {
      this.canvas = canvas; const g = this.g = canvas.getContext('webgl', { alpha: true, antialias: true, premultipliedAlpha: true, preserveDrawingBuffer: !!navigator.webdriver }); if (!g) throw new Error('no webgl');
      const program = this.program = (v, f, names) => { const p = g.createProgram(); for (const [type, src] of [[g.VERTEX_SHADER, v], [g.FRAGMENT_SHADER, f]]) { const s = g.createShader(type); g.shaderSource(s, src); g.compileShader(s); g.attachShader(p, s); } names.forEach((n, i) => g.bindAttribLocation(p, i, n)); g.linkProgram(p); return p; };
      this.mark = program(MARK_V, MARK_F, ['position', 'normal']); this.light = program(GLOW_V, GLOW_F, ['position', 'on', 'tint']); this.at = new Map(); if (!g.getProgramParameter(this.mark, g.LINK_STATUS)) throw new Error(g.getProgramInfoLog(this.mark));
      this.parts = []; const d = new DataView(mesh); let o = 0;
      const upload = this.upload = (target, data) => { const b = g.createBuffer(); g.bindBuffer(target, b); g.bufferData(target, data, g.STATIC_DRAW); return b; };
      for (let i = 0; i < 2; i++) { const n = d.getInt32(o, true) * 12, c = d.getInt32(o + 4, true); o += 8; this.parts.push({ points: upload(g.ARRAY_BUFFER, mesh.slice(o, o + n)), corners: upload(g.ELEMENT_ARRAY_BUFFER, mesh.slice(o + n, o + n + c * 2)), count: c }); o += n + c * 2; }
      this.strokes = g.createBuffer(); this.order = g.createBuffer();
      g.useProgram(this.mark); g.uniform3f(this.u('room'), .012, .012, .016); g.uniform1f(this.u('eye'), EYE); g.enable(g.DEPTH_TEST); g.enable(g.CULL_FACE);
    }
    u(n, p = this.mark) { let all = this.at.get(p); if (!all) this.at.set(p, all = {}); return all[n] ??= this.g.getUniformLocation(p, n); }
    size(w, h) { if (this.canvas.width !== w || this.canvas.height !== h) { this.canvas.width = w; this.canvas.height = h; } }
    lamps(x, y, bright, p = this.mark) {
      const g = this.g, all = [[0, 140, 40, 300, 50, 8, 8, 8], [-150, 20, 90, 50, 240, 4, 4, 4], [170, 10, 50, 30, 260, 4.5, .45, .19], [0, -130, 40, 260, 50, .3, .24, 1.2], [70 + 90 * x, 90 - 70 * y, 150, 120, 10, 9, 9, 9], [-60, -40, 170, 60, 8, 3, 3, 3]], lamp = [], across = [], up = [], light = [];
      for (const l of all) { const to = unit(l.slice(0, 3)), a = unit(cross([0, 1, 0], to)), b = cross(to, a); lamp.push(...l.slice(0, 3)); across.push(...a.map(v => v * l[3] / 2)); up.push(...b.map(v => v * l[4] / 2)); light.push(...l.slice(5).map(v => v * bright)); }
      g.uniform3fv(this.u('lamp', p), lamp); g.uniform3fv(this.u('across', p), across); g.uniform3fv(this.u('up', p), up); g.uniform3fv(this.u('light', p), light);
    }
    /** places: one matrix for each half, or null for light alone. bright: how strong the lamps are. shade: 1 white, 0 black. */
    draw({ places, puppy = null, x, y, tall, shade = 1, life = 1, gaze = [0, 0], bright = 1, glow = null, cover = 0 }) {
      const g = this.g, w = this.canvas.width, h = this.canvas.height; g.viewport(0, 0, w, h); g.clearColor(0, 0, 0, 0); g.clear(g.COLOR_BUFFER_BIT | g.DEPTH_BUFFER_BIT);
      const f = EYE / (TALL / 2) * tall, ox = 2 * x / w - 1, oy = 1 - 2 * y / h, depth = (FAR + NEAR) / (NEAR - FAR);
      const view = new Float32Array([f / w, 0, 0, 0, 0, f / h, 0, 0, -ox, -oy, depth, -1, ox * EYE, oy * EYE, -EYE * depth + 2 * FAR * NEAR / (NEAR - FAR), EYE]);
      if (puppy) puppy.draw(view, gaze);
      else if (places) {
        g.useProgram(this.mark); g.uniformMatrix4fv(this.u('view'), false, view); g.uniform1f(this.u('life'), life); this.lamps(gaze[0], gaze[1], bright); g.enableVertexAttribArray(0); g.enableVertexAttribArray(1);
        this.parts.forEach((p, i) => {
          g.uniformMatrix4fv(this.u('turn'), false, places[i]); if (i) g.uniform3f(this.u('color'), 1, .027, .005); else { const c = .007 + .913 * shade * shade; g.uniform3f(this.u('color'), c, c, c * .98); }
          g.bindBuffer(g.ARRAY_BUFFER, p.points); g.bindBuffer(g.ELEMENT_ARRAY_BUFFER, p.corners); g.vertexAttribPointer(0, 3, g.SHORT, false, 12, 0); g.vertexAttribPointer(1, 3, g.SHORT, true, 12, 6); g.drawElements(g.TRIANGLES, p.count, g.UNSIGNED_SHORT, 0);
        });
      }
      if (glow?.pieces) {
        g.useProgram(this.light); g.uniformMatrix4fv(this.u('view', this.light), false, view); g.uniform1f(this.u('cover', this.light), cover); g.enable(g.BLEND); g.blendFunc(g.ONE, g.ONE_MINUS_SRC_ALPHA); g.depthMask(false); g.disable(g.CULL_FACE);
        if (this.room !== glow.max) { this.room = glow.max; const i = new Uint16Array(glow.max * 6); for (let k = 0; k < glow.max; k++) i.set([0, 1, 2, 0, 2, 3].map(c => k * 4 + c), k * 6); g.bindBuffer(g.ELEMENT_ARRAY_BUFFER, this.order); g.bufferData(g.ELEMENT_ARRAY_BUFFER, i, g.STATIC_DRAW); } else g.bindBuffer(g.ELEMENT_ARRAY_BUFFER, this.order);
        g.bindBuffer(g.ARRAY_BUFFER, this.strokes); g.bufferData(g.ARRAY_BUFFER, glow.corners.subarray(0, glow.pieces * 4 * SIZE), g.STREAM_DRAW);
        [[0, 3, 0], [1, 2, 12], [2, 3, 20]].forEach(([a, n, from]) => { g.enableVertexAttribArray(a); g.vertexAttribPointer(a, n, g.FLOAT, false, SIZE * 4, from); }); g.drawElements(g.TRIANGLES, glow.pieces * 6, g.UNSIGNED_SHORT, 0);
        g.disableVertexAttribArray(2); g.depthMask(true); g.disable(g.BLEND); g.enable(g.CULL_FACE);
      }
    }
  }
  Mark3D.REST = .46; Mark3D.TILT = .24; Mark3D.PUPPY_REST = .2; Mark3D.PUPPY_TILT = .07; Mark3D.Glow = Glow; Mark3D.math = { times, move, scale, rx, ry, rz };
  /** Where both halves are. Angles in radians. lead and wing can stray from their places: { x, y, z, lean, flip }. */
  Mark3D.pose = ({ yaw = .46, behind = yaw, tilt = .24, roll = 0, hop = 0, squash = 0, dx = 0, lead = {}, wing = {} } = {}) => [[lead, behind, -24, -8], [wing, yaw, 20, 2]].map(([f, turn, cx, cy]) => {
    const s = Math.max(-.3, Math.min(.3, squash));
    return [scale(1 + s * .55, 1 - s, 1 + s * .55), rz(roll), rx(tilt), ry(turn), move(cx + (f.x || 0), cy + (f.y || 0), f.z || 0), rz(f.lean || 0), ry(f.flip || 0), move(-cx, -cy, 0)].reduce(times, move(dx, hop - s * 30, 0));
  });
  window.Mark3D = Mark3D;
})();
