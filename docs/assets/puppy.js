/*
 * What the W at the top turns into when it is touched. The same puppy as in the app: Puppy.kt says how it moves,
 * puppy_vert.glsl and puppy_frag.glsl how it looks, video/puppy.py makes its shape. alive.js decides what it does.
 */
(() => {
  const EYE = 310, FULL = Math.PI * 2, BAND = 26, ROUND = 36, { times, move, scale, rx, ry, rz } = Mark3D.math;
  const PUPPY_V = `// Two shapes in one: a0 is what it is, a1 what it melts into. ex: how its colours are divided, its shade, how far it bends.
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
}`;
  const PUPPY_F = `precision highp float;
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
}`;
  const SHADOW_V = `attribute vec2 position;
uniform mat4 view;
// Where the middle is, how wide, how dark.
uniform highp vec4 spot;
varying vec2 u;
void main() {
    u = position;
    gl_Position = view * vec4(spot.x + position.x * spot.z, spot.y, position.y * spot.z * 0.8 - 4.0, 1.0);
}`;
  const SHADOW_F = `precision mediump float;
uniform highp vec4 spot;
varying vec2 u;
void main() {
    float d = max(1.0 - dot(u, u), 0.0);
    gl_FragColor = vec4(0.0, 0.0, 0.0, spot.w * d * d);
}`;
  const PARTS = ['wLead', 'wWing', 'head', 'body', 'armLeft', 'armRight', 'tail', 'earLeft', 'earRight', 'hair', 'collar', 'ball', 'lid', 'nose', 'lipLeft', 'lipRight', 'gladLeft', 'gladRight', 'napLeft', 'napRight', 'mouth', 'tongue'];
  const RED = [1, .027, .005], COLLAR = [.55, .009, .004], GOLD = [1, .55, .14], SNOW = [.92, .906, .88], INK = [.035, .012, .01], GLOW_RED = [1, .2, .08], GLOW_WHITE = [1, .86, .78], GLOW_ROSE = [1, .5, .38];
  const { sin, cos, abs, max, min, tanh, random, PI } = Math, unit = x => min(1, max(0, x)), ease = x => (x = unit(x)) * x * (3 - 2 * x);
  // Shoots a little over its goal, so that things pop out rather than grow.
  const pop = x => 1 + 3.4 * (unit(x) - 1) ** 3 + 2.4 * (unit(x) - 1) ** 2, soft = a => .5 * tanh(a / .5);
  const on = (m, ...more) => more.reduce(times, m), about = (m, x, y, z, ...more) => on(m, move(x, y, z), ...more, move(-x, -y, -z)), all = s => scale(s, s, s);

  class Spring { constructor(k, d) { this.k = k; this.d = d; this.v = this.goal = this.s = 0; } step(h) { this.s += (this.k * (this.goal - this.v) - this.d * this.s) * h; this.v += this.s * h; } }

  class Puppy {
    /** happens: told 'leap' when it jumps up to change and 'land' when it has. */
    constructor(mark, mesh, happens) {
      this.mark = mark; this.happens = happens; const g = this.g = mark.g;
      this.on = this.changing = false; this.since = 0; this.time = 0; this.wagging = 0; this.sparks = []; this.rings = []; this.glow = new Mark3D.Glow(340); this.pieces = [];
      const s = this.s = { headTurn: [75, 9.5], headNod: [75, 9.5], headBank: [80, 8], earLeft: [120, 6.5], earRight: [105, 6.5], earLift: [110, 8], lookX: [160, 18], lookY: [160, 18], lid: [420, 34], low: [260, 28], mouth: [170, 15], tongue: [110, 11], paw: [95, 10], tail: [70, 8], wag: [14, 7] };
      for (const k in s) s[k] = new Spring(...s[k]); this.until = { mouth: -1, pant: -1, paw: -1, smile: -1, talk: -1, bank: -1, glad: -1 }; this.tilted = 0; this.blinkAt = 2; this.blinkGap = 1; this.shakeAt = this.flipAt = -9;
      this.fur = mark.program(PUPPY_V, PUPPY_F, ['a0', 'n0', 'a1', 'n1', 'mask', 'more']); this.dark = mark.program(SHADOW_V, SHADOW_F, ['position']);
      // Unpacks what video/puppy_web.py packed: each column as steps from the row above, low bytes first, then high bytes.
      const d = new DataView(mesh), bytes = new Uint8Array(mesh); let o = 0; this.parts = {};
      const column = (to, from, every, many) => { for (let i = 0, v = 0; i < many; i++) { const q = bytes[o + i] | bytes[o + many + i] << 8; v += (q >> 1) ^ -(q & 1); to[from + i * every] = v; } o += many * 2; };
      for (const name of PARTS) { const n = d.getInt32(o, true), count = d.getInt32(o + 4, true), size = d.getInt32(o + 8, true) ? 32 : 16, wide = size / 2, rows = new Int16Array(n * wide), order = new Uint16Array(count); o += 12; for (let c = 0; c < wide; c++) column(rows, c, wide, n); for (let c = 0; c < 3; c++) column(order, c, 3, count / 3); this.parts[name] = { points: mark.upload(g.ARRAY_BUFFER, rows), corners: mark.upload(g.ELEMENT_ARRAY_BUFFER, order), count, size }; }
      this.square = mark.upload(g.ARRAY_BUFFER, new Int8Array([-1, 1, 1, 1, -1, -1, 1, -1]));
    }
    /** Waits until the driver has made the programs, where it can do that beside the page, so that nothing stutters. */
    async ready() {
      const g = this.g, mark = this.mark, side = g.getExtension('KHR_parallel_shader_compile'); if (side) while (![this.fur, this.dark].every(p => g.getProgramParameter(p, side.COMPLETION_STATUS_KHR)) && !g.isContextLost()) await new Promise(r => setTimeout(r, 40));
      if (!g.getProgramParameter(this.fur, g.LINK_STATUS)) throw new Error('no puppy'); g.useProgram(this.fur); g.uniform3f(mark.u('room', this.fur), .02, .02, .025); g.uniform1f(mark.u('eye', this.fur), EYE); g.uniform1f(mark.u('life', this.fur), 1); return this;
    }

    // -- The change

    change() { this.on = !this.on; this.changing = true; this.since = 0; for (const k in this.until) this.until[k] = -1; this.sparks = []; this.rings = []; }
    get here() { return this.on || this.changing; }
    get back() { return this.changing && !this.on; }
    bell(a, b) { return this.since > a && this.since < b ? sin(PI * (this.since - a) / (b - a)) ** 2 : 0; }
    over(a, b) { return ease((this.since - a) / (b - a)); }
    /** Three of its values: at rest, on the way to the puppy, on the way back. */
    way(rest, there, back) { return !this.changing ? rest : this.on ? there() : back(); }
    /** 0 is the W, 1 the puppy. */
    get shape() { return this.way(+this.on, () => this.over(.46, 1.1), () => 1 - this.over(.42, 1.06)); }
    get paint() { return this.way(+this.on, () => this.over(1.05, 1.62), () => 1 - this.over(.12, .62)); }
    get face() { return this.way(+this.on, () => unit((this.since - 1.1) / .26), () => 1 - unit((this.since - .28) / .26)); }
    get melt() { return this.way(0, () => this.bell(.4, 1.2), () => this.bell(.34, 1.2)); }
    get apart() { return this.way(0, () => this.bell(.36, .95), () => this.bell(.8, 1.42)); }
    get air() { return this.way(0, () => this.bell(.38, 1.34) * 26, () => this.bell(.3, 1.42) * 14); }
    get edge() { return this.way(0, () => this.bell(1, 1.66), () => this.bell(.1, .66)); }
    get tremble() { return this.changing && this.on && this.since < .4 ? sin(this.since * 95) * this.since * 3 : 0; }
    /** Extra turns on the way. They end where they began. */
    get whirl() { return this.way(0, () => FULL * 2 * this.over(.36, 1.42), () => { const q = unit(this.since / 1.5); return FULL * 3 * (q < .6 ? 1.45 * q * q : 1 - (1 - q) ** 2 * 2.98); }); }
    limb(comes, goes) { return this.way(+this.on, () => unit((this.since - comes) / .3), () => 1 - unit((this.since - goes) / .22)); }

    // -- What it does

    for(what, seconds) { this.until[what] = this.time + seconds; }
    is(what) { return this.time < this.until[what]; }
    shake() { this.shakeAt = this.time; }
    get shaking() { const t = this.time - this.shakeAt; return t > 0 && t < .55 ? sin(t * 46) * sin(PI * t / .55) ** 2 : 0; }
    somersault() { this.flipAt = this.time + .04; this.for('pant', 1.4); }
    get flip() { const t = this.time - this.flipAt; return t > 0 && t < .68 ? -FULL * ease(t / .68) : 0; }
    flap(by) { this.s.earLeft.s += by; this.s.earRight.s += by * .93; }
    bark() { this.for('mouth', .16); this.s.headNod.s -= 2.6; this.flap(4); }
    paw() { this.for('paw', 1.3); this.bank(.16, 1.3); this.for('pant', 1.1); }
    bank(by, seconds) { this.tilted = by; this.for('bank', seconds); }
    glitter() { if (this.sparks.length < 60) this.burst(12, this.air, 120, 60); }
    get shut() { const t = this.time - this.blinkAt; return t > 0 && t < .2 ? (1 - abs(t - .1) / .1) * .7 : 0; }

    /** mood: '', 'sulking', 'dizzy' or 'stroked'. look: where the pointer is, from -1 to 1, or null. */
    feel(mood, look) {
      const s = this.s, cross = mood === 'sulking', dizzy = mood === 'dizzy', stroked = mood === 'stroked', eager = this.is('pant') || stroked, l = look || { x: 0, y: 0 };
      s.lid.goal = stroked || this.is('smile') ? 1 : 0; s.low.goal = dizzy ? .8 : cross ? .55 : 0;
      s.mouth.goal = cross ? 0 : eager || dizzy ? .95 : this.is('mouth') ? .8 : this.is('talk') ? .5 + .45 * sin(this.time * 24) : 0; s.tongue.goal = (eager || dizzy) && !cross ? 1 : 0;
      s.headTurn.goal = cross ? 0 : l.x * .6; s.headNod.goal = cross ? .16 : l.y * (l.y < 0 ? .2 : .28); s.headBank.goal = dizzy ? sin(this.time * 7) * .22 : this.is('bank') ? this.tilted : 0;
      s.lookX.goal = l.x * 1.1; s.lookY.goal = -l.y; s.paw.goal = this.is('paw') ? 1.42 : 0; s.tail.goal = stroked ? .18 : 0; s.wag.goal = cross ? 0 : stroked ? 2.1 : this.is('glad') ? 1.9 : .55;
    }

    step(dt, hopSpeed) {
      this.time += dt;
      if (this.changing) {
        const before = this.since, at = t => before < t && this.since >= t; this.since += dt;
        if (this.on) {
          if (at(.38)) { this.burst(14, -46, 90, 30); this.rings.push({ y: -46, age: 0 }); this.happens('leap'); }
          if (at(1.32)) { this.burst(22, -46, 150, 50); this.rings.push({ y: -46, age: 0 }); this.flap(13); this.shakeAt = this.time + .1; this.happens('land'); }
          if (this.since > 2) { this.changing = false; this.for('pant', 1.3); this.for('glad', 1.6); }
        } else {
          if (at(.1)) this.happens('leap');
          if (at(1.42)) { this.burst(20, 0, 150, 30); this.rings.push({ y: -44, age: 0 }); this.happens('land'); }
          if (this.since > 1.6) this.changing = false;
        }
      }
      for (const s of this.sparks) { s.age += dt; s.v[1] -= 190 * dt; for (let i = 0; i < 3; i++) { s.at[i] += s.v[i] * dt; s.v[i] *= 1 - 1.6 * dt; } if (s.at[1] < -47) { s.at[1] = -47; s.v[1] *= -.45; } }
      for (const r of this.rings) r.age += dt; this.sparks = this.sparks.filter(s => s.age < s.life); this.rings = this.rings.filter(r => r.age < .6);
      if (!this.here) { for (const k in this.s) this.s[k].v = this.s[k].goal = this.s[k].s = 0; return; }
      if (this.time > this.blinkAt + 1.6 + this.blinkGap) { this.blinkAt = this.time; this.blinkGap = random() * 3.4; }
      this.wagging += dt * (5 + this.s.wag.v * 8.5); this.s.earLift.s -= hopSpeed * dt * .05;
      for (let i = 0; i < 5; i++) for (const k in this.s) this.s[k].step(dt / 5);
      // Shakes itself dry.
      if (this.changing && this.on && abs(this.shaking) > .8 && this.sparks.length < 60) for (let i = 0; i < 2; i++) { const side = this.shaking > 0 ? 1 : -1; this.sparks.push({ at: [side * 34, 8 + random() * 26, 8], v: [side * (90 + 90 * random()), 60 + 60 * random(), 30 * random()], life: .35 + .3 * random(), red: random() < .5, age: 0 }); }
    }

    // -- Light

    burst(many, y, speed, up) { for (let i = 0; i < many; i++) { const a = random() * FULL, v = speed * (.45 + .55 * random()); this.sparks.push({ at: [cos(a) * 24, y, sin(a) * 20], v: [cos(a) * v, up * (.4 + random()), sin(a) * v * .7], life: .45 + .4 * random(), red: random() < .55, age: 0 }); } }

    /** Bands that wind around it while it changes, rings where it jumps and lands, sparks. */
    shine(bright) {
      const out = this.glow, tint = red => red ? GLOW_RED : bright ? GLOW_ROSE : GLOW_WHITE, wind = this.way(0, () => this.bell(.16, 1.42), () => this.bell(.1, 1.35)), { back, air, melt } = this; out.clear();
      if (wind > .02) for (let r = 0; r < 3; r++) for (let i = 0, last; i <= BAND; i++) {
        const q = i / BAND, a = this.time * 11 - q * 3.4 + r * 2.094, high = unit(this.since / (back ? 1.4 : 1.3) - q * .25), y = (back ? -1 : 1) * (92 * high - 46) + r * 7 - 7 + air + sin(a * 1.5 + r) * 7, far = 66 - 24 * (q * .3 + melt * .5), p = [cos(a) * far, y, sin(a) * far], wide = (2.6 * (1 - q) + .3) * unit(q * 7);
        if (last) out.piece(last, p, wide, wide, 0, tint(r !== 1), wind * (1 - q) ** 1.6 * (p[2] > 0 ? 1.5 : .8)); last = p;
      }
      for (const s of this.sparks) { const left = 1 - s.age / s.life; out.piece(s.at, s.at.map((x, i) => x - s.v[i] * .022), 1.5 * left + .4, .3, 1, tint(s.red), 1.9 * left); }
      for (const { y, age } of this.rings) { const k = age / .6, far = 20 + 72 * (1 - (1 - k) ** 3), wide = 2.4 * (1 - k) + .4, p = i => { const a = i * FULL / ROUND; return [cos(a) * far, y, sin(a) * far * .8]; }; for (let i = 0; i < ROUND; i++) out.piece(p(i), p(i + 1), wide, wide, 0, GLOW_RED, 1.1 * (1 - k) ** 1.5); }
      if (melt > .05) out.dot(0, air - 4, -40, 70, [1, .25, .1], melt * .5);
      return out;
    }

    // -- One frame

    /** m: how the whole holds itself, as for Mark3D.pose(). */
    pose(m) {
      const s = this.s, t = this.shape, face = this.face, shaking = this.shaking, gloss = 1 - .8 * t, size = 1 - .13 * t, high = m.hop + this.air, low = 1 + max(0, high) * .03;
      const flat = max(-.35, min(.35, m.squash + (this.changing && this.on && this.since < .38 ? ease(this.since / .3) * .2 : 0))), wide = (1 + flat * .55) * size;
      this.shadow = [this.tremble, -55 + 7 * t, 50 + (1 - 1 / low) * 20, .62 * t / low]; this.hot = this.melt * .75 + (this.changing && this.on && this.since < .4 ? this.since * .3 * sin(this.since * 95) : 0);
      const wag = s.wag.v; this.ears = [soft(s.earLeft.v + max(0, shaking) * .6), soft(s.earRight.v + max(0, -shaking) * .6), soft(s.earLift.v), 0]; this.limbs = [sin(this.wagging) * .16 * min(2, max(0, wag)), s.tail.v + .05 * cos(this.wagging * 2) * wag, 0, s.paw.v * (1 + (s.paw.goal > 0 ? .1 * sin(this.time * 12) : 0))];

      const root = on(move(this.tremble, high - flat * 30, 0), scale(wide, (1 - flat) * size, wide), rz(m.roll + shaking * .09), rx(m.tilt + this.flip)), w = max(0, 1 - t * 2), own = 1 - t;
      const half = (f, yaw, cx, cy, side) => { const a = this.apart * side; return on(root, ry(yaw + this.whirl), move(cx * w + f.x * own + a * 20, cy * w + f.y * own, -a * 24), rz(f.lean * own - a * .35), ry(f.flip * own - a * 1.1), move(-cx * w, -cy * w, 0)); };
      const k = unit((t - .55) / .45), body = half(m.wing, m.yaw, 20, 2, 1), head = about(on(half(m.lead, m.behind + (m.yaw - m.behind) * t, -24, -8, -1), move(0, m.hopSpeed * -.012 * k, 0)), 0, -10, -3, ry((s.headTurn.v + shaking * .42) * k), rx(s.headNod.v * k), rz((s.headBank.v + shaking * .34) * k));
      const lips = on(head, move(0, -4, 31)), near = EYE / (EYE - lips[14]); this.lips = [lips[12] * near, lips[13] * near]; // where its words come from
      const white = [.92, .92 * (1 - .015 * unit(t * 2)), .92 * (.98 - .025 * unit(t * 2))], wave = this.melt * 2.1, add = this.pieces = [];
      if (t < .5) { add.push({ part: 'wLead', at: head, color: white, melt: t * 2, wave, gloss }, { part: 'wWing', at: body, color: RED, melt: t * 2, wave, gloss }); return this; }
      const solid = (1 - t) * 2, paint = (1 - this.paint) * 34;
      // The head starts white and the red runs over it. With the body it is the other way round.
      add.push({ part: 'head', at: head, color: white, melt: solid, wave, paint, cheek: .75 * face, gloss }, { part: 'body', at: body, color: white, melt: solid, wave, paint: -paint, gloss });
      const grow = (part, out, to, x, y, z, color, kind, own = 99) => { if (out < .02) return; const s = pop(out); add.push({ part, at: about(to, x, y, z, scale(s * (1 + .35 * (1 - out)), s, s)), color, kind, paint: own, wave: wave * .6, gloss }); };
      const legs = this.limb(.86, .42), ears = this.limb(1.02, .32);
      grow('armLeft', legs, body, -9.5, -27, 8, white, 0, -paint); grow('armRight', legs, body, 9.5, -27, 8, white, 4, -paint); grow('tail', this.limb(.94, .36), body, 0, -38, -20, white, 3, -paint);
      grow('earLeft', ears, head, -25, 37, -2, RED, 1); grow('earRight', ears, head, 25, 37, -2, RED, 2); grow('hair', this.limb(1.12, .26), head, 0, 42, 2, white, 0);
      if (face > .03) this.features(head, body, white, pop(face), gloss);
      return this;
    }

    features(head, body, white, f, gloss) {
      const s = this.s, add = (part, at, color, skin = 0, melt = 0, shine = gloss) => this.pieces.push({ part, at, color, skin, melt, gloss: shine }), own = on(head, all(f));
      add('collar', about(body, 0, -14, 0, all(f)), COLLAR, 0, 0, .6); const tag = on(body, move(0, -25.13, 22.76), rx(-.12), all(f)); add('ball', on(tag, scale(5.6, 5.6, 1.5)), GOLD, 6);
      const w = on(tag, move(0, 0, 1.7), scale(.082, .082, .09)); add('wLead', w, SNOW); add('wWing', w, RED);
      const shut = max(unit(s.lid.v), this.shut);
      for (const side of [-1, 1]) {
        if (shut > .72) { add(side < 0 ? 'gladLeft' : 'gladRight', own, INK, 6); continue; }
        const at = on(head, move(side * 16.2, 12.6, 24.06), ry(side * .34), rx(-.06), all(f)), lid = (angle, below) => add('lid', on(at, rz(below ? PI : 0), rx(angle), scale(8.7, 9.6, 4.9)), side < 0 ? white : RED, 2);
        add('ball', on(at, scale(8.3, 9.1, 4.2)), INK, 1); if (shut > .05) lid(-.95 + shut * 1.9, false); if (s.low.v > .02) lid(-1 + s.low.v, true);
      }
      add('nose', about(head, 0, 8, 30, all(f)), INK, 4); for (const lip of ['lipLeft', 'lipRight']) add(lip, about(head, 0, 0, 20, all(f)), INK, 6);
      const open = unit(s.mouth.v * (1 + .05 * sin(this.time * 15))), out = min(1.15, max(0, s.tongue.v)) * (1 + .12 * sin(this.time * 15)); if (open <= .03) return;
      add('mouth', own, INK, 3, 1 - open); if (out > .05) add('tongue', about(head, 0, -6.6, 29.57, scale(.75 + .25 * min(1, out), out * max(.3, open), 1)), INK, 5);
    }

    draw(view, gaze) {
      const g = this.g, mark = this.mark, s = this.s, u = n => mark.u(n, this.fur);
      // Its shadow lies under everything.
      g.useProgram(this.dark); g.uniformMatrix4fv(mark.u('view', this.dark), false, view); g.uniform4fv(mark.u('spot', this.dark), this.shadow); g.disable(g.DEPTH_TEST); g.disable(g.CULL_FACE); g.enable(g.BLEND); g.blendFunc(g.ONE, g.ONE_MINUS_SRC_ALPHA);
      g.enableVertexAttribArray(0); g.disableVertexAttribArray(1); g.bindBuffer(g.ARRAY_BUFFER, this.square); g.vertexAttribPointer(0, 2, g.BYTE, false, 2, 0); g.drawArrays(g.TRIANGLE_STRIP, 0, 4); g.enable(g.DEPTH_TEST); g.enable(g.CULL_FACE); g.disable(g.BLEND);
      g.useProgram(this.fur); g.uniformMatrix4fv(u('view'), false, view); mark.lamps(gaze[0], gaze[1], 1, this.fur); g.uniform1f(u('time'), this.time % 100); g.uniform1f(u('ground'), this.face); g.uniform1f(u('edge'), this.edge); g.uniform1f(u('hot'), this.hot); g.uniform2f(u('look'), s.lookX.v, s.lookY.v); g.uniform4fv(u('ear'), this.ears); g.uniform4fv(u('limb'), this.limbs);
      for (let i = 1; i < 6; i++) g.enableVertexAttribArray(i);
      for (const p of this.pieces) {
        const { points, corners, count, size } = this.parts[p.part], other = size === 32 ? 16 : 0; g.uniformMatrix4fv(u('turn'), false, p.at); g.uniform3fv(u('color'), p.color);
        g.uniform1f(u('skin'), p.skin || 0); g.uniform1f(u('kind'), p.kind || 0); g.uniform1f(u('paint'), p.paint ?? 99); g.uniform1f(u('melt'), p.melt || 0); g.uniform1f(u('wave'), p.wave || 0); g.uniform1f(u('cheek'), p.cheek || 0); g.uniform1f(u('gloss'), p.gloss);
        g.bindBuffer(g.ARRAY_BUFFER, points); g.bindBuffer(g.ELEMENT_ARRAY_BUFFER, corners); g.vertexAttribPointer(0, 3, g.SHORT, false, size, 0); g.vertexAttribPointer(5, 2, g.UNSIGNED_BYTE, true, size, 6); g.vertexAttribPointer(1, 3, g.SHORT, true, size, 8); g.vertexAttribPointer(4, 1, g.SHORT, true, size, 14);
        g.vertexAttribPointer(2, 3, g.SHORT, false, size, other); g.vertexAttribPointer(3, 3, g.SHORT, true, size, other + 8); g.drawElements(g.TRIANGLES, count, g.UNSIGNED_SHORT, 0);
      }
      for (let i = 2; i < 6; i++) g.disableVertexAttribArray(i);
    }
  }
  Mark3D.Puppy = Puppy;
})();
