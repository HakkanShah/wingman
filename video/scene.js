/* The video, as a function of time: seek(t) draws the moment t. 120 beats a minute, so a bar is 2 seconds. music.py has the same times. */
const W = innerWidth, H = innerHeight, tall = H > W, u = Math.min(W, H) / 1080, LENGTH = 44;
const $ = id => document.getElementById(id), clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v)), mix = (a, b, p) => a + (b - a) * p;
const span = (t, a, b) => clamp((t - a) / (b - a)), out = p => 1 - Math.pow(1 - clamp(p), 4), glide = p => { p = clamp(p); return p < .5 ? 4 * p ** 3 : 1 - 4 * (1 - p) ** 3; }, both = p => { p = clamp(p); return p < .5 ? 8 * p ** 4 : 1 - 8 * (1 - p) ** 4; };
const kickAt = (t, at, size, speed, fade) => t < at ? 0 : size * Math.sin((t - at) * speed) * Math.exp(-(t - at) * fade);
const make = (tag, cls, parent) => { const e = document.createElement(tag); e.className = cls; parent.append(e); return e; };
const FLARE = '#ff3b1f', INK = '#0b0b0c', PALE = '#f6f6f4', TONES = WingmanTones, rgb = c => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16) / 255);
let seed = 5; const random = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647; }, around = r => (random() * 2 - 1) * r;
for (const id of ['room', 'mark']) { $(id).width = W; $(id).height = H; }

/* ---- The phone and what happens on it ---- */
const P = new Phone($('phone'), { deep: 12 }), wy = 470, panes = wingmanPanes(P, '../docs/assets/'), QUESTION = 'dinner at 8 tonight? that new place';
P.pop = false; P.send_ = P.send; const tap = () => { P.press(); P.tapFinger(); };
P.queue.push(...[
  [0, () => { P.finger = { x: 250, y: 820, a: 0 }; P.type(''); P.say('you', 'hey, reached home?'); P.say('me', 'yes just now'); P.say('you', QUESTION); }],
  [12.3, () => { P.press(); P.move(326, wy + 14, .6); }], [13, () => { tap(); P.write(.7); }], [13.3, () => P.move(214, 560, .8)],
  [14.86, () => P.move(214, 420, .3)], [15, () => P.step(1)], [15.35, () => P.move(214, 540, .4)], [15.86, () => P.move(214, 420, .3)], [16, () => P.step(1)], [16.35, () => P.move(226, 484, .5)],
  [17, () => { P.tapFinger(); P.use(); }], [17.25, () => P.move(328, 734, .6)], [18, () => { P.tapFinger(); P.send(); }], [18.2, () => P.move(320, 880, .5, 0)], [19, () => P.say('you', '8:30 works! see you')],
].map(([t, fn]) => ({ t, fn }))); P.queue.sort((a, b) => a.t - b.t);
const STARTS = [20, 22, 23, 24, 25, 26, 26.5, 27, 27.5], tone = t => STARTS.reduce((v, at, i) => i ? v + out(span(t, at - .06, at + .26)) : 0, 0);

/* ---- The camera: which point of the phone (fx, fy) sits where (x, y), how large, and turned how far ---- */
const pose = (fx, fy, x, y, s, rx, ry, rz) => ({ fx, fy, x, y, s, rx, ry, rz }), X = (wide, high) => tall ? high : wide;
const face = X([1400, 540, 1.26], [540, 1270, 1.62]), near = X([1450, 590, 1.92], [650, 1500, 2.1]), full = (rx, ry, rz) => pose(180, 390, ...face, rx, ry, rz), close = (fx, rx, ry, rz) => pose(fx, 470, ...near, rx, ry, rz);
const cam = [
  [0, 0, pose(180, 390, X(1500, 640), X(1560, 2700), X(1.6, 2.1), 46, 58, -16)], [11.5, 1.3, full(7, -20, 3), out], [12.75, .8, close(270, 9, -25, 4)], [14.2, .9, close(205, 7, 17, -2)], [15.45, .8, close(205, 8, -14, 2)],
  [16.6, .7, full(6, 19, -3)], [17.4, .7, full(8, -20, 3)], [19.2, 1.05, full(6, 344, 3)],
  [21.8, .5, full(7, 375, -3)], [22.8, .5, full(6, 343, 3)], [23.8, .5, full(8, 376, -4)], [24.8, .5, full(5, 342, 4)], [25.8, .4, full(8, 374, -3)], [26.35, .35, full(5, 345, 3)], [26.85, .35, full(8, 375, -3)], [27.35, .35, full(6, 346, 2)],
  [27.58, .66, pose(180, 390, X(1330, 540), X(560, 1330), X(1.3, 1.62), 12, 698, 5)], [31.45, .8, pose(180, 390, X(1500, 640), X(1700, 2900), 1.5, 40, 650, 16), p => p * p * p],
];
function camera(t) {
  let now = { ...cam[0][2] };
  for (const [at, dur, to, how = glide] of cam) { if (t < at) break; const p = dur ? how(span(t, at, at + dur)) : 1; for (const k in now) now[k] = mix(now[k], to[k], p); }
  now.ry += Math.sin(t * .9) * 2.2; now.rx += Math.cos(t * .8) * 1.5; now.y += Math.sin(t * 1.2) * 7;
  // Every kick gives it a tiny push.
  if (t > 12.4 && t < 31.5) now.s *= 1 + .008 * Math.exp(-((t % .5) * 14));
  return now;
}
let at = cam[0][2];
function place(t) {
  const c = at = camera(t), seen = t > 11.5 && t < 32.2; $('stage').style.display = seen ? '' : 'none'; if (!seen) return;
  $('phone').style.transform = `translate(${c.x * u}px,${c.y * u}px) rotateX(${c.rx}deg) rotateY(${c.ry}deg) rotateZ(${c.rz}deg) scale3d(${c.s * u},${c.s * u},${c.s * u}) translate(${-c.fx}px,${-c.fy}px)`;
  const turn = ((c.ry + 180) % 360 + 360) % 360 - 180; P.el.glare.style.background = `linear-gradient(${112 + c.rz * 3}deg, #fff0 ${26 + turn * 1.3}%, #ffffff24 ${40 + turn * 1.3}%, #ffffff0c ${50 + turn * 1.3}%, #fff0 ${51 + turn * 1.3}%)`;
  // The page changes while the phone shows its back.
  const page = t < 19.72 ? 0 : t < 27.91 ? 1 : 2; panes.style(page === 1, tone(t)); panes.home(page === 2);
}
/** Where something on the phone is on the screen: its middle and its height, without the camera's shake. */
const where = el => { const r = el.getBoundingClientRect(); return { x: r.left + r.width / 2 - shift.x, y: r.top + r.height / 2 - shift.y, h: r.height }; };

/* ---- Words ---- */
const L0 = X(120, 84), big = X(164, 142);
const LINES = [
  { a: 10, b: 11.35, text: 'A wingman|for every chat.', y: X(690, 1190), center: 1, size: X(118, 126) },
  { a: 12.5, b: 14.1, text: 'Tap the *W.*' }, { a: 14.3, b: 16.5, text: 'Swipe for|another.' }, { a: 16.65, b: 17.6, text: 'Tap to|*use* it.' }, { a: 17.75, b: 19.3, text: 'You press|*send.*' },
  { a: 20.12, b: 21.75, text: 'Nine ways|to say it.', color: INK },
  ...TONES.slice(1).map((n, i) => ({ a: STARTS[i + 1], b: (STARTS[i + 2] ?? 28) - .2, text: ['yep, 8', 'only if I|can blame you|when we lose', "no no, I'd|much rather|fold laundry", 'coming.|someone there|has to know|football', "yeah|I'm in", "I'd love to,|thank you", 'Coming.|8 pm.', "Yes, I'll be|there at 8."][i], color: n.ink, size: i === 0 ? X(260, 270) : i === 3 ? X(134, 108) : i > 3 ? X(176, 158) : X(134, 132), each: i > 3 ? .02 : .035, quick: i > 3 ? .28 : .4, tag: n.name })),
  { a: 28.15, b: 29.75, text: "And it's|*alive.*" }, { a: 29.9, b: 30.9, text: 'Poke it.|*Spin* it.' }, { a: 31, b: 31.8, text: '*Annoy* it.' },
  { a: 32.1, b: 33.3, text: 'Saved only|on *your phone.*', size: X(134, 142) }, { a: 33.45, b: 34.5, text: 'Your own|*AI key.*', size: X(134, 142) }, { a: 34.65, b: 35.5, text: 'Nothing sends|without *your tap.*', size: X(122, 122) },
  { a: 36.2, b: 37.75, text: 'Right where|you *chat.*', y: X(760, 1330), center: 1, size: X(120, 136) },
];
function lineOf(l) {
  const el = l.el = make('div', 'line', $('lines')); el.style.fontSize = (l.size || big) * u + 'px'; el.style.color = l.color || PALE; el.style.left = (l.center ? 0 : L0) * u + 'px'; if (l.center) { el.style.width = '100%'; el.style.textAlign = 'center'; }
  let hot = false; l.words = [];
  l.text.split('|').forEach((row, r) => { const div = make('div', '', el); for (const raw of row.split(/(?<= )/)) { const i = make('i', '', make('b', '', div)); if (raw.startsWith('*')) hot = true; if (hot) i.style.color = FLARE; if (raw.slice(1).includes('*')) hot = false; i.textContent = raw.replaceAll('*', ''); l.words.push(i); } });
  if (l.tag) { l.name = make('div', 'line', $('lines')); l.name.textContent = l.tag; l.name.style.cssText = `font-size:${50 * u}px;color:${l.color};left:${L0 * u}px;letter-spacing:-.02em`; }
}
LINES.forEach(lineOf);
const settle = () => LINES.forEach(l => { const top = l.y != null ? l.y * u : tall ? (l.text.includes('|') ? 190 : 240) * u : (H - l.el.offsetHeight) / 2; l.el.style.top = top + 'px'; if (l.name) { l.name.style.top = top - (tall ? 82 : 92) * u + 'px'; } });
function words(t) {
  for (const l of LINES) {
    const seen = t >= l.a - .02 && t < l.b + .35, v = seen ? 'visible' : 'hidden'; l.el.style.visibility = v; if (l.name) l.name.style.visibility = v; if (!seen) continue;
    const quick = l.quick ?? .62; l.words.forEach((i, n) => { const p = out((t - l.a - n * (l.each ?? .07)) / quick), q = both((t - l.b - n * .02) / .26); i.style.transform = `translateY(${(1 - p) * 118 - q * 118}%) rotate(${(1 - p) * 8}deg)`; });
    if (l.name) l.name.style.opacity = span(t, l.a + .02, l.a + .15) * (1 - span(t, l.b, l.b + .15));
  }
}

/* ---- 0 to 8: a message, and no idea what to say ---- */
const WORDS = [[1.75, 'yeah sure', 2.75], [3.25, 'haha ok', 4], [4.5, 'sounds good?', 5.75]], typed = $('typed');
function typing(t) {
  let text = ''; for (const [a, w, d] of WORDS) if (t >= a) text = t < d ? w.slice(0, Math.floor((t - a) / .065) + 1) : w.slice(0, Math.max(0, w.length - 1 - Math.floor((t - d) / .03)));
  const gone = span(t, 6.35, 6.75), last = [...WORDS].reverse().find(w => t >= w[0]), busy = last && (t < last[0] + last[1].length * .065 + .1 || (t >= last[2] && t < last[2] + .5));
  typed.style.visibility = t > 1.2 && t < 6.75 ? 'visible' : 'hidden'; typed.firstChild.textContent = text; typed.style.fontSize = X(170, 158) * u + 'px'; typed.style.top = X(560, 960) * u + 'px';
  typed.lastChild.style.opacity = (busy || (t * 1.6) % 1 < .55 ? 1 : 0) * span(t, 1.2, 1.3); typed.style.transform = `scale(${1 + t * .008 - .5 * gone})`; typed.style.opacity = 1 - gone;
}
const at8 = [['dinner at 8 tonight?', .5, X(960, 540), X(350, 640), 1.55]];
const CROWD = [...at8, ['you there?', 3, X(330, 250), X(260, 330), 1], ['hello??', 4, X(1600, 830), X(300, 430), 1.15], ['bro', 4.5, X(260, 190), X(840, 1330), 1.3], ['so?', 5, X(1690, 890), X(820, 1250), .8], ['say something', 5.25, X(620, 350), X(140, 200), .75], ['are you coming', 5.5, X(1330, 700), X(950, 1500), 1.05], ['??', 5.75, X(120, 120), X(520, 860), 1.5, 1], ['I can see you typing', 6, X(560, 400), X(960, 1660), .8], ['ok then', 6.125, X(1770, 960), X(480, 1090), .95], ['?', 6.25, X(1200, 660), X(160, 300), 1.7, 1], ['hey', 6.375, X(940, 520), X(1000, 1780), .7], ['...', 6.5, X(1500, 120), X(960, 1130), 1.2]];
for (const b of CROWD) { b.el = make('div', 'bub' + (b[5] ? ' hot' : ''), $('crowd')); b.el.textContent = b[0]; b.el.style.fontSize = 46 * b[4] * u + 'px'; if (b !== CROWD[0] && Math.abs(b[4] - 1.05) > .2) b.el.style.filter = `blur(${Math.abs(b[4] - 1.05) * 7 * u}px)`; }
const flying = make('div', 'bub sent', $('ahead')); flying.textContent = 'could we do 8:30?';
function crowd(t) {
  $('crowd').style.display = t < 7.8 ? '' : 'none';
  if (t < 7.8) CROWD.forEach((b, i) => {
    const age = t - b[1], suck = Math.pow(span(t, 6.55 + i * .03, 7.35 + i * .03), 2.4), turn = suck * 3.4 + i, r = (1 - suck) * suck * 300 * u, p = springAt(age, .5, 230), z = b[4];
    const x = mix(b[2] * u + Math.sin(t * .8 + i * 2) * 16 * z * u, CX * u, suck) + Math.cos(turn) * r, y = mix(b[3] * u - (i ? age * 20 * z * u : 0), CY * u, suck) + Math.sin(turn) * r;
    b.el.style.transform = `translate(${x - b.w / 2}px,${y - b.h / 2}px) perspective(${900 * u}px) rotateX(${(1 - p) * 60}deg) rotateY(${Math.sin(t * .7 + i) * 9}deg) rotate(${(i ? (i % 2 ? 1 : -1) * 4 : -1.5) + suck * 90}deg) scale(${Math.max(0, p) * (1 + (i ? .012 : .022) * age) * (1 - suck)})`; b.el.style.opacity = age < 0 ? 0 : 1;
  });
  // The sent reply leaves the phone, towards us.
  const f = span(t, 18.02, 18.85), g = f * f; flying.style.visibility = f > 0 && f < 1 ? 'visible' : 'hidden'; if (f > 0 && f < 1) { flying.style.fontSize = 44 * u + 'px'; flying.style.transform = `translate(${mix(X(1560, 760), X(1240, 420), g) * u - flying.w / 2}px,${mix(X(500, 1080), -330, g) * u}px) rotate(${-4 - g * 16}deg) scale(${.7 + g * 4})`; flying.style.opacity = Math.min(1, f / .08); }
}

/* ---- The W ---- */
const CX = X(960, 540), CY = X(440, 800), LOCK = 1.35, DEEP = 700, FROM = 8 - LOCK, { REST, TILT, Glow } = Mark3D, TURN = Math.PI * 2, glow = new Glow(520);
let gl; const room = new Room($('room'));
/** The way of each half to the strike, as in the app's opening (Opening.kt). */
function path(side, t) {
  const p = clamp(t / LOCK), q = Math.max(0, 1 - p / .84), a = Math.pow(q, 1.4) * 10 + (side > 0 ? 0 : Math.PI), r = 120 * Math.pow(q, .8) * (.5 + .5 * Math.sin(Math.PI * Math.pow(p, .7))), v = clamp((p - .62) / .38), k = v / .62;
  const pull = 37 * (v < .62 ? k * k * (3 - 2 * k) : 1 - Math.pow((v - .62) / .38, 2.4));
  return [Math.cos(a) * r + side * pull, Math.sin(a) * r * .9 + side * pull * .22, -DEEP * .85 * Math.pow(q, 1.6) + 85 * Math.sin(Math.PI * Math.pow(p, 1.5)) ** 2 * Math.pow(q, .3) + pull * .5];
}
const placed = (side, t) => { const p = path(side, t), x = side > 0 ? 20 : -24, y = side > 0 ? 2 : -8, z = -x * Math.sin(REST); return [p[0] + x * Math.cos(REST), p[1] + y * Math.cos(TILT) - z * Math.sin(TILT), p[2] + y * Math.sin(TILT) + z * Math.cos(TILT)]; };
const flyer = (side, t) => { const p = path(side, t), y = p[1] * Math.cos(TILT) + p[2] * Math.sin(TILT), z = p[2] * Math.cos(TILT) - p[1] * Math.sin(TILT), left = 1 - glide(t / (LOCK * .8)); return { x: p[0] * Math.cos(REST) - z * Math.sin(REST), y, z: z * Math.cos(REST) + p[0] * Math.sin(REST), flip: side * 2 * TURN * left, lean: side * .9 * left }; };
const sparksOf = (n, power) => Array.from({ length: n }, () => { const a = random() * TURN, up = around(1), flat = Math.sqrt(1 - up * up), v = (130 + 440 * random() ** 2) * power; return [Math.cos(a) * flat * v, up * v, Math.sin(a) * flat * v * .6, .5 + random() * .8, random()]; });
const BLOWS = [[8, sparksOf(130, 1.1)], [36, sparksOf(130, 1.2)], [38, sparksOf(60, .7)], [30.05, sparksOf(40, .6)]], STARS = Array.from({ length: 80 }, () => [around(X(360, 190)), around(X(200, 340)), random() * DEEP]), DUST = Array.from({ length: 46 }, () => [random(), random(), .35 + random() * 1.3, random() * 9]);
const beats = (t, size) => size * Math.abs(Math.sin(Math.PI * t * 2)) * 1;

/** Its place, pose and light at a moment, or null. */
function mark(t) {
  const m = { x: CX * u, y: CY * u, tall: X(640, 700) * u, yaw: REST, tilt: TILT, roll: 0, hop: 0, squash: 0, lead: {}, wing: {}, bright: 1, life: 1, gaze: [Math.sin(t * .9), Math.cos(t * .7) * .6] };
  if (t < FROM) return null;
  if (t < 8) return Object.assign(m, { lead: flyer(-1, t - FROM), wing: flyer(1, t - FROM) });
  const hit = at => { m.squash += kickAt(t, at, .30, 21, 7); m.hop += kickAt(t, at, 9, 13, 5); m.lead.x = (m.lead.x || 0) - Math.abs(kickAt(t, at, 13, 17, 7)); m.wing.x = (m.wing.x || 0) + Math.abs(kickAt(t, at, 13, 17, 7)); m.lead.lean = (m.lead.lean || 0) + kickAt(t, at, -.3, 19, 6); m.wing.lean = (m.wing.lean || 0) + kickAt(t, at, .3, 19, 6); };
  if (t < 12.35) {
    hit(8); m.bright += 1.4 * Math.exp(-(t - 8) * 5); m.yaw += Math.sin((t - 8) * .9) * .3 + TURN * glide(span(t, 9.3, 10.1)); m.tilt += Math.sin((t - 8) * 1.3) * .06; m.tall *= 1 + .02 * (t - 8);
    for (const b of [10, 10.5, 11]) { m.hop += t > b && t < b + .4 ? 15 * Math.sin(Math.PI * (t - b) / .4) : 0; m.squash += kickAt(t, b + .4, .16, 26, 9); m.roll += kickAt(t, b, b === 10.5 ? -.14 : .14, 9, 5); }
    // It ducks, and leaps into the phone.
    m.squash += .24 * span(t, 11.35, 11.55) * (1 - span(t, 11.55, 11.65)); const p = glide(span(t, 11.55, 12.3)); if (p > 0) { const to = where(P.el.solid); m.x = mix(m.x, to.x, p); m.y = mix(m.y, to.y, p) - Math.sin(Math.PI * p) * 190 * u; m.tall = mix(m.tall, to.h * 1.42, p); m.yaw = mix(m.yaw, REST - .46 + TURN * 3, p); m.tilt = mix(m.tilt, .05, p); }
    return m;
  }
  if (t < 28.02) return null;
  if (t < 32) {
    // Out of the phone, larger than it.
    const from = where(panes.spot), p = out(span(t, 28.02, 28.5)), away = both(span(t, 31.6, 32)); m.x = mix(from.x, X(1330, 600) * u, p); m.y = mix(from.y, X(330, 840) * u, p) + Math.sin(t * 2) * 8 * u; m.tall = mix(from.h, X(700, 780) * u, p);
    m.yaw = REST - (1 - p) * 4; hit(28.5); m.roll += t > 29 ? .13 * Math.sin((t - 29) * 34) * Math.exp(-(t - 29) * 4.5) : 0; m.hop += t > 29 && t < 29.6 ? 9 * Math.abs(Math.sin((t - 29) * Math.PI / .15)) * (1 - (t - 29) / .6) : 0;
    m.yaw += TURN * 3 * (1 - Math.pow(1 - span(t, 29.95, 30.9), 2.6)); const sulk = springAt(t - 31, .6, 120); m.yaw += (Math.PI - .7) * sulk; m.behind = m.yaw + .25 * kickAt(t, 30, 1.2, 5, 2.5); m.roll += .07 * sulk; m.tilt += .16 * sulk; m.hop -= 5 * sulk; m.yaw -= .9 * glide(span(t, 31.45, 31.65)); m.behind -= .9 * glide(span(t, 31.45, 31.65));
    m.x = mix(m.x, X(1490, 540) * u, away); m.y = mix(m.y, X(540, 1180) * u, away); m.bright = 1 - .75 * away; return m;
  }
  if (t < 36) {
    // Quiet: large, dim, turning slowly. Then it gathers itself.
    const up = span(t, 35, 36); Object.assign(m, { x: X(1490, 540) * u, y: X(540, 1230) * u, tall: X(820, 1040) * u * (1 + .03 * (t - 32) - .28 * glide(up)), bright: .25 + .10 * Math.sin((t - 32) * 1.6) + .7 * up * up, yaw: REST - .75 + (t - 32) * .36 + TURN * 3 * up ** 3 });
    const go = glide(span(t, 35.55, 36)); m.x = mix(m.x, CX * u, go); m.y = mix(m.y, X(400, 760) * u, go); m.squash = .2 * up * up; m.wing.x = 14 * up * up; m.lead.x = -14 * up * up; return m;
  }
  const end = glide(span(t, 37.6, 38.05)); hit(36); hit(38); m.bright += 1.3 * Math.exp(-(t - 36) * 5) + (t > 38 ? .6 * Math.exp(-(t - 38) * 5) : 0);
  m.y = mix(X(400, 760), X(300, 610), end) * u; m.tall = mix(X(560, 640), X(470, 640), end) * u; m.yaw += Math.sin((t - 36) * 1.1) * .32 + TURN * end + TURN * glide(span(t, 41.15, 42)); m.behind = m.yaw - .12 * Math.sin((t - 36) * 2.2);
  if (t > 38.4 && t < 41.9) { const b = (t * 1) % 1; m.hop += 9 * Math.sin(Math.PI * clamp(b / .42)) * span(t, 38.9, 39.1); m.squash += .07 * Math.exp(-Math.max(0, b - .42) * 9) * (b > .42 ? Math.sin((b - .42) * 24) : 0); m.roll += .05 * Math.sin(Math.PI * t); } hit(42);
  return m;
}
/** Everything that glows: dust, rushing stars, what the halves leave behind them, sparks. In the W's own space. */
function lights(t, m) {
  glow.clear(); const since = t - 8, s = t - FROM;
  if (t > 6.2 && t < 9) { const fly = clamp(s / LOCK), rush = span(t, 6.2, 7.2) * (since > 0 ? Math.exp(-since * 7) : 1); for (const k of STARS) { const far = DEEP * .5 * (s + 1) + DEEP * 1.1 * fly * fly, z = 230 - ((k[2] + DEEP * 8 - far) % DEEP), seen = clamp((z + DEEP) / 500) * Math.min(1, (230 - z) / 60); glow.piece([k[0], k[1], z], [k[0], k[1], z - 14 - 70 * fly], .9, .5, 1, [1, .62, .5], .5 * rush * seen); } }
  if (s > 0 && t < 8.5) for (const side of [-1, 1]) {
    let a = placed(side, s); for (let i = 1; i <= 40; i++) { const then = s - i * .012, b = placed(side, then); if (then >= 0 && then <= LOCK) { const k = 1 - i / 41, dim = Math.min(1, s / .25) * k * k; glow.piece(a, b, (side > 0 ? 9 : 7) * k + 1.4, (side > 0 ? 9 : 7) * k + 1.4, 0, side > 0 ? [1, .24, .1] : [1, .86, .74], (side > 0 ? .75 : .5) * dim); glow.piece(a, b, 2.2 * k, 2.2 * k, 0, [1, .9, .8], .7 * dim); } a = b; }
    const p = placed(side, s), far = clamp(-p[2] / 260); if (s < LOCK) glow.dot(...p, 46, side > 0 ? [1, .35, .18] : [1, .8, .65], far * Math.min(1, s / .2));
  }
  for (const [at, sparks] of BLOWS) { const e = t - at; if (e < 0 || e > 1.5) continue; const f = Math.exp(-e * 5); if (at !== 30.05) { glow.dot(0, 0, 20, 60 + 260 * (1 - f), [1, .55, .32], f * f * (at === 38 ? .5 : 1)); glow.dot(0, 0, 30, 90, [1, .95, .85], f ** 3 * (at === 38 ? .3 : .9)); }
    for (const k of sparks) { const left = 1 - e / k[3]; if (left <= 0) continue; const go = (x, i) => k[i] * (1 - Math.exp(-3.2 * x)) / 3.2 * 1.5 - (i === 1 ? 95 * x * x : 0), b = Math.max(0, e - .03); glow.piece([go(e, 0), go(e, 1), go(e, 2)], [go(b, 0), go(b, 1), go(b, 2)], 1.5 * left + .5, .3, 1, [1, .45 + .5 * k[4], .15 + .6 * k[4]], left); } }
  // While it is whirled it draws rings of light.
  const spin = span(t, 29.95, 30.05) * (1 - span(t, 30.3, 30.9)) + (t > 35.3 && t < 36 ? span(t, 35.3, 35.9) : 0); if (spin > 0) for (const [r, y, c] of [[74, 14, [1, .3, .14]], [66, -16, [1, .85, .75]]]) for (let i = 0; i < 30; i++) { const w = a => [Math.cos(a) * r, y + Math.sin(a) * r * .22, Math.sin(a) * r], a = m.yaw * -1 + i * .1 + (y > 0 ? 0 : Math.PI), k = 1 - i / 30; glow.piece(w(a), w(a + .1), 2.6 * k, 2.6 * k, 0, c, .7 * k * k * spin); }
  // Dust, across the whole picture and not only around the W.
  if (t < 19.9 || t > 28.1) { const unit = 150 / m.tall; for (const [x, y, z, a] of DUST) glow.dot(((x + t * .006 * z) % 1 * W - m.x) * unit, (m.y - ((y + 1 - t * .012 * z % 1) % 1) * H) * unit, 0, (1.6 + 2.4 * z) * u * unit * 1.4, [1, .72, .62], (.10 + .16 * z * (.5 + .5 * Math.sin(t * 1.1 + a))) * Math.min(1, t)); }
}

/* ---- The name ---- */
const svg = $('name'), WIDE = 676.4; svg.innerHTML = `<defs><linearGradient id="shine" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="180" y2="40"><stop offset="0" stop-color="#d9d6d3"/><stop offset=".5" stop-color="#fff"/><stop offset="1" stop-color="#d9d6d3"/></linearGradient></defs>${[...WingmanMark.matchAll(/d="([^"]+)"/g)].map((m, i) => `<path fill="${i ? FLARE : 'url(#shine)'}" d="${m[1]}"/>`).join('')}${WingmanLetters.map(d => `<path fill="url(#shine)" d="${d}"/>`).join('')}`;
const letters = [...svg.children].slice(1), shine = svg.querySelector('#shine');
function name(t) {
  const first = t < 20, a = first ? 8.12 : 38.1, b = first ? 9.7 : 99, seen = t >= a && t < b + .5; svg.style.visibility = seen ? 'visible' : 'hidden'; if (!seen) return;
  const wide = X(760, 800) * u, s = wide / WIDE, x = (W - wide) / 2, y = (first ? X(790, 1230) : X(520, 930)) * u, g = mix(-.3, 1.4, first ? span(t, 8.6, 9.3) : span((t - 38.7) % 2, 0, .8)) * WIDE; shine.setAttribute('gradientTransform', `translate(${g} 0)`);
  letters.forEach((el, i) => { const p = out(span(t, a + i * .035, a + i * .035 + .5)), q = both((t - b - i * .02) / .3); el.setAttribute('transform', `translate(${x - (1 - p) * 130 * u} ${y - q * 60 * u}) scale(${s})`); el.style.opacity = p * (1 - q); });
}

/* ---- The apps go round it ---- */
const APPS = ['whatsapp', 'business', 'telegram'].map(n => { const e = make('img', '', $('ahead')); e.src = `../docs/assets/${n}.svg`; return e; });
function apps(t) {
  const seen = t > 35.95 && t < 38.2; APPS.forEach((e, i) => {
    e.style.visibility = seen ? 'visible' : 'hidden'; if (!seen) return; const p = springAt(t - 36 - i * .25, .55, 120), q = both(span(t, 37.6, 38.05)), a = (t - 36) * 1.7 + i * TURN / 3 + .4, r = X(470, 390) * u * p * (1 - q), z = Math.sin(a), k = (1 + .32 * z) * p * (1 - q);
    const to = z > 0 ? $('ahead') : $('behind'); if (e.parentNode !== to) to.append(e); e.style.transform = `translate(${CX * u + Math.cos(a) * r - 85 * u}px,${(X(400, 760) + 70 * z) * u + Math.sin(a) * r * .16 - 85 * u}px) scale(${k}) rotate(${Math.sin(t * 2 + i) * 6}deg)`; e.style.filter = `brightness(${.72 + .28 * (z * .5 + .5)})`;
  });
}

/* ---- The finger that plays with the W ---- */
const MOVES = [[28.1, X(1700, 900), X(760, 1180), 0], [28.5, X(1400, 660), X(350, 860), 1], [28.8, X(1480, 740), X(430, 950), 1], [29, X(1400, 660), X(340, 850), 1], [29.4, X(1560, 850), X(400, 900), 1], [29.93, X(1560, 850), X(330, 830), 1], [30.2, X(1060, 200), X(300, 800), 1], [30.45, X(980, 100), X(320, 830), 0], [30.9, X(1400, 660), X(420, 930), 0], [31, X(1360, 620), X(350, 850), 1], [31.35, X(1500, 800), X(640, 1200), 0]];
function touch(t) {
  const i = MOVES.findIndex(m => m[0] > t), el = $('touch'); el.style.visibility = i > 0 ? 'visible' : 'hidden'; if (i < 1) return; const a = MOVES[i - 1], b = MOVES[i], p = glide(span(t, a[0], b[0])), down = [28.5, 29, 29.95, 31].reduce((v, x) => Math.max(v, Math.exp(-Math.abs(t - x) * 14)), 0);
  el.style.transform = `translate(${(mix(a[1], b[1], p) - 37) * u}px,${(mix(a[2], b[2], p) - 37) * u}px) scale(${1.1 - .28 * down})`; el.style.opacity = mix(a[3], b[3], p) * .94;
}

/* ---- The end ---- */
$('end').style.top = X(650, 1110) * u + 'px';
function end(t) { $('end').style.visibility = t >= 38.4 ? 'visible' : 'hidden'; if (t >= 38.4) [...$('end').children].forEach((k, i) => { const a = [38.5, 39, 39.6][i], p = i === 1 ? springAt(t - a, .5, 220) : out((t - a) / .7); k.style.transform = i === 1 ? `scale(${(.6 + .4 * p) * (1 + .012 * Math.exp(-((t % .5) * 12)) * (t < 42 ? 1 : 0))})` : `translateY(${(1 - p) * 70 * u}px)`; k.style.opacity = clamp((t - a) / .2); }); }

let shift = { x: 0, y: 0 };
window.seek = t => {
  P.tick(t); const blow = BLOWS.slice(0, 3).reduce((v, [at], i) => v + kickAt(t, at, i === 2 ? 9 : 22, 75, 8), 0) + kickAt(t, 28, 12, 70, 9); shift = { x: blow * u, y: blow * .5 * u }; $('scene').style.transform = blow ? `translate(${shift.x}px,${shift.y}px)` : '';
  place(t); P.el.solid.style.visibility = t < 12.28 ? 'hidden' : ''; crowd(t); typing(t); words(t); name(t); apps(t); touch(t); end(t);
  // Until it lands, the glass is not there yet either.
  P.el.glass.style.opacity = span(t, 12.2, 12.35);
  const m = mark(t), any = m || { x: CX * u, y: CY * u, tall: X(640, 700) * u, yaw: 0 }; lights(t, any); gl.draw({ places: m && Mark3D.pose(m), x: any.x, y: any.y, tall: any.tall, life: any.life ?? 1, bright: any.bright ?? 1, gaze: any.gaze, glow }); $('mark').style.visibility = t < 19.95 || t > 27.95 ? 'visible' : 'hidden';

  // The light in the room follows what matters.
  const near = span(t, 6.6, 8), ph = t > 11.5 && t < 32, S = Math.max(W, H), on = { x: ph ? at.x * u : any.x, y: ph ? Math.min(at.y, H / u) * u : any.y }, quiet = span(t, 31.7, 32.1) * (1 - span(t, 35.4, 36)), pulse = .10 * Math.exp(-((t % .5) * 9)) * (t > 8 && t < 42 && !quiet ? 1 : 0);
  const main = t < 8 ? .10 + .75 * near * near : 1 - .72 * quiet + pulse, spots = [[on.x, on.y, S * (.52 + .05 * Math.sin(t * .7)), main, [.72, .20, .10]], [W * .04, H * .98, S * .55, t < 8 ? .42 : .30, [.10, .15, .44]], [W * (tall ? 1.05 : 1), H * .02, S * .42, t < 8 ? .10 + .2 * near : .26, [.42, .12, .10]]];
  const waves = [[8, 0], [8, .1], [36, 0], [38, 0], [13, 1], [28, 0], [28.5, 2], [30, 2], [42, 0]].filter(w => t >= w[0] + (w[1] === .1 ? .1 : 0) && t < w[0] + 1).slice(-4).map(([a, kind]) => { const p = span(t, a + (kind === .1 ? .1 : 0), a + (kind === .1 ? 1 : .9)), o = kind === 1 ? where(P.el.w) : any; return [o.x, o.y, out(p) * S * (kind ? .42 : .72), (1 - p) ** 2 * (kind ? .5 : .8)]; }); while (waves.length < 4) waves.push([0, 0, 0, 0]);
  // Each style opens out of the phone and covers the one before.
  let under = null, over = null, hole = [0, 0, 0, 0]; if (t >= 19.93 && t < 28.6) { let i = STARTS.length - 1; while (i > 0 && t < STARTS[i] - .06) i--; const back = t >= 27.93, from = back ? 27.93 : i ? STARTS[i] - .06 : 19.93, p = span(t, from, from + (i > 4 && !back ? .42 : .55)), cx = at.x * u, cy = Math.min(at.y * u, H * .8), far = Math.hypot(Math.max(cx, W - cx), Math.max(cy, H - cy));
    under = back ? rgb(TONES[8].color) : i ? rgb(TONES[i - 1].color) : null; over = back ? null : rgb(TONES[i].color); hole = [cx, cy, glide(.18 + p * .82) * far * 1.04, (1 - p) * .55]; if (back && p >= 1) { under = null; hole = [0, 0, 0, 0]; } }
  room.draw({ time: t, rays: t < 6.5 ? 0 : (t < 8 ? near * .5 : ((ph ? .34 : .6) + pulse * 3) * (1 - quiet)), spots, waves, under, over, hole, flash: BLOWS.slice(0, 3).reduce((v, [a], i) => v + (t >= a ? Math.exp(-(t - a) * 7) * (i === 2 ? .3 : .75) : 0), 0) });
};
window.LENGTH = LENGTH; window.phone = P;
window.ready = Promise.all([...[400, 500, 600].map(w => document.fonts.load(w + ' 20px Archivo')), fetch('../docs/assets/mark.bin').then(r => r.arrayBuffer()).then(b => { gl = new Mark3D($('mark'), b); }), ...[...document.images].map(i => i.decode()), new Promise(r => { const i = new Image(); i.onload = r; i.src = '../docs/assets/w-turns.webp'; })]).then(() => { for (const b of [...CROWD, { el: flying }]) { b.w = b.el.offsetWidth; b.h = b.el.offsetHeight; flying.w = b.w; } settle(); });
if (!navigator.webdriver) ready.then(() => { const t0 = performance.now(); const f = n => { const t = (n - t0) / 1000; seek(Math.min(t, LENGTH - .01)); if (t < LENGTH) requestAnimationFrame(f); }; requestAnimationFrame(f); });
