/* The film, as a function of time: seek(t) draws the moment t. 120 beats a minute, so a bar is 2 seconds. */
const tall = innerHeight > innerWidth, W = innerWidth, H = innerHeight, u = Math.min(W, H) / 1080, LENGTH = 32;
const $ = id => document.getElementById(id), clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v)), mix = (a, b, p) => a + (b - a) * p;
const span = (t, a, b) => clamp((t - a) / (b - a)), out = p => 1 - Math.pow(1 - clamp(p), 4), both = p => { p = clamp(p); return p < .5 ? 8 * p ** 4 : 1 - 8 * (1 - p) ** 4; }, glide = p => { p = clamp(p); return p < .5 ? 4 * p ** 3 : 1 - 4 * (1 - p) ** 3; };
const FLARE = '#ff3b1f', INK = '#0b0b0c', PALE = '#f6f6f4';
const make = (tag, cls, parent) => { const e = document.createElement(tag); e.className = cls; parent.append(e); return e; };

/* ---- The phone and what happens on it ---- */
const P = new Phone($('phone'), { deep: 12 }), wy = 470, panes = wingmanPanes(P), QUESTION = 'dinner at 8 tonight? that new place';
const tap = () => { P.press(); P.tapFinger(); };
const TYPING = [[.5, 'yeah sure', 1.25], [1.65, 'haha ok', 2.2], [2.5, 'sounds good', 3.15]];
const story = [
  [0, () => { P.finger = { x: 250, y: 820, a: 0 }; P.keyboard(true); P.kb[2] = -9; P.say('you', 'hey, reached home?'); P.say('me', 'yes just now'); P.say('you', QUESTION); P.msgs.forEach(m => { m.t = -9; }); P.el.w.style.visibility = P.el.glass.style.visibility = 'hidden'; }],
  [4.6, () => { P.clear(); P.type(''); P.keyboard(false); P.el.w.style.visibility = P.el.glass.style.visibility = ''; P.say('you', 'hey, reached home?'); P.say('me', 'yes just now'); }],
  [6.9, () => P.say('you', QUESTION)],
  [7.0, () => P.move(328, wy + 12, .7)], [7.75, () => { tap(); P.write(.7); }], [7.95, () => P.move(230, 640, .6, 0)],
  [9.3, () => P.move(214, 516, .5)], [10, () => { P.step(1); P.move(214, 440, .4); }], [10.45, () => P.move(214, 516, .35)], [11, () => { P.step(1); P.move(214, 440, .35); }], [11.35, () => P.move(226, 492, .3)], [11.55, () => P.step(-1)],
  [12, () => { P.tapFinger(); P.use(); }], [12.25, () => P.move(328, 734, .6)], [13, () => { P.tapFinger(); P.send(); }], [13.2, () => P.move(320, 860, .5, 0)],
  [14, () => { P.clear(); P.say('you', QUESTION); }],
  [14.1, () => P.move(328, wy + 12, .4)], [14.5, () => { tap(); P.open(); }], [14.8, () => P.move(184, 496, .4)],
  [15.3, () => { P.move(184, 432, .4); P.spin(2); }], [15.8, () => { P.tapFinger(); P.pick(); P.move(200, 640, .5, 0); }],
  [17.5, () => P.open()], [17.75, () => P.spin(3)], [18.05, () => P.pick()], [19.5, () => P.open()], [19.75, () => P.spin(4)], [20.05, () => P.pick()],
  [22, () => { P.run++; P.go('button', { w: 56, h: 56 }); P.mode = 0; }], [24.3, () => { P.type('in! see you at 8'); P.move(300, 860, .1, 0); }], [24.75, () => P.move(328, 734, .4)], [25.25, () => { P.tapFinger(); P.send(); }], [25.45, () => P.move(328, 860, .4, 0)],
  [28, () => { P.clear(); P.say('you', 'you free on friday?'); }], [28.9, () => { P.press(); P.at = 0; }],
];
for (const [a, word, d] of TYPING) {
  [...word].forEach((c, i) => story.push([a + i * .06, () => { P.type(word.slice(0, i + 1)); P.typedAt = -9; P.key(c); }]));
  for (let i = 1; i <= word.length; i++) story.push([d + i * .03, () => { P.type(word.slice(0, word.length - i)); P.typedAt = -9; P.key('>'); }]);
}
const write = P.write.bind(P); P.write = w => write(w ?? .4);
P.pop = false;
P.queue.push(...story.map(([t, fn]) => ({ t, fn }))); P.queue.sort((a, b) => a.t - b.t);

/* ---- The camera: which point of the phone (fx, fy) sits where on the screen (x, y), how large, and turned how far ---- */
const M = Math.min(W * .44, H * .5) / u, FLIP = M / 150;
const pose = (fx, fy, x, y, s, rx, ry, rz) => ({ fx, fy, x, y, s, rx, ry, rz });
const cam = tall ? [
  [0, 0, pose(180, 560, 580, 1660, 2.1, 26, -30, 8)], [0, 3.5, pose(180, 560, 540, 1610, 1.95, 12, -12, 3)],
  [3.4, 1.3, pose(180, 390, 540, 921.6, FLIP, 0, 180, 0)],
  [5.7, 0, pose(180, 390, 700, 2100, 2.1, 40, 46, -14)], [5.75, 1.35, pose(180, 390, 540, 1230, 1.62, 7, -16, 2)],
  [7.2, .8, pose(290, 470, 730, 1540, 2.12, 9, -22, 3)], [9.1, .8, pose(200, 470, 590, 1540, 2.12, 8, 16, -2)],
  [11.8, .8, pose(180, 390, 540, 1230, 1.62, 7, 17, -2)], [13.9, .7, pose(230, 470, 640, 1540, 2.12, 9, -20, 3)],
  [15.6, .7, pose(200, 470, 590, 1540, 2.12, 8, 18, -3)], [17.6, .7, pose(200, 470, 590, 1540, 2.12, 8, -18, 3)], [19.6, .7, pose(200, 470, 590, 1540, 2.12, 9, 18, -4)],
  [22, .9, pose(180, 390, 540, 1235, 1.64, 6, -20, 3)], [23.45, .7, pose(180, 390, 540, 1235, 1.64, 6, 20, -3)], [24.7, .7, pose(180, 390, 540, 1235, 1.64, 8, -16, 2)],
  [25.75, .6, pose(180, 390, 540, 2900, 1.5, 30, -60, 10)], [28, 0, pose(180, 390, 540, 2600, 1.7, 50, -30, 10)], [28.2, 1.4, pose(180, 390, 540, 1640, 1.6, 26, -20, 7)],
] : [
  [0, 0, pose(180, 560, 1330, 660, 2.0, 22, -36, 8)], [0, 3.5, pose(180, 560, 1330, 620, 1.85, 12, -20, 3)],
  [3.4, 1.3, pose(180, 390, 960, 518.4, FLIP, 0, 180, 0)],
  [5.7, 0, pose(180, 390, 1500, 1500, 1.6, 40, 50, -14)], [5.75, 1.35, pose(180, 390, 1400, 540, 1.26, 6, -20, 2)],
  [7.2, .8, pose(260, 470, 1490, 590, 1.95, 8, -24, 3)], [9.1, .8, pose(200, 470, 1420, 590, 1.95, 7, 17, -2)],
  [11.8, .8, pose(180, 390, 1400, 540, 1.26, 6, 20, -2)], [13.9, .7, pose(230, 470, 1470, 590, 1.95, 8, -22, 3)],
  [15.6, .7, pose(200, 470, 1420, 580, 2.0, 7, 19, -3)], [17.6, .7, pose(200, 470, 1420, 580, 2.0, 7, -19, 3)], [19.6, .7, pose(200, 470, 1420, 580, 2.0, 8, 19, -4)],
  [22, .9, pose(180, 390, 1400, 540, 1.26, 6, -22, 3)], [23.45, .7, pose(180, 390, 1400, 540, 1.26, 6, 22, -3)], [24.7, .7, pose(180, 390, 1400, 540, 1.26, 7, -18, 2)],
  [25.75, .6, pose(180, 390, 1400, 1700, 1.2, 30, -60, 10)], [28, 0, pose(180, 390, 1500, 1600, 1.5, 50, -40, 10)], [28.2, 1.4, pose(180, 390, 1480, 570, 1.24, 12, -24, 5)],
];
function camera(t) {
  let now = { ...cam[0][2] };
  for (const [at, dur, to] of cam) { if (t < at) break; const p = dur ? (at === 0 || at === 28.2 || at === 5.75 ? out(span(t, at, at + dur)) : glide((t - at) / dur)) : 1; for (const k in now) now[k] = mix(now[k], to[k], p); }
  const calm = 1 - span(t, 3.4, 4) + span(t, 5.8, 6.4);
  now.ry += Math.sin(t * .9) * 2.4 * calm; now.rx += Math.cos(t * .8) * 1.6 * calm; now.y += Math.sin(t * 1.2) * 7 * calm;
  // Every kick gives it a tiny push.
  if (t > 6 && t < 22) now.s *= 1 + .007 * Math.exp(-((t % .5) * 14));
  return now;
}
let at = cam[0][2];
function place(t) {
  const c = at = camera(t), el = $('phone');
  const seen = (t < 4.75) || (t > 5.75 && t < 26.4) || t >= 28.15;
  el.style.visibility = seen ? 'visible' : 'hidden'; $('stage').style.display = seen ? '' : 'none'; if (!seen) { $('shadow').style.opacity = 0; return; }
  el.style.transform = `translate(${c.x * u}px,${c.y * u}px) rotateX(${c.rx}deg) rotateY(${c.ry}deg) rotateZ(${c.rz}deg) scale3d(${c.s * u},${c.s * u},${c.s * u}) translate(${-c.fx}px,${-c.fy}px)`;
  P.el.glare.style.background = `linear-gradient(${112 + c.rz * 3}deg, #fff0 ${26 + c.ry * 1.3}%, #ffffff38 ${40 + c.ry * 1.3}%, #ffffff14 ${50 + c.ry * 1.3}%, #fff0 ${51 + c.ry * 1.3}%)`;
  // Turned round, the edges melt into the black so that only the W is left.
  const edge = 1 - span(t, 4.25, 4.7); if (t < 5.7) { document.querySelectorAll('.ph-side,.ph-key').forEach(x => { x.style.opacity = edge; }); P.el.back.firstChild.style.opacity = edge; P.el.back.style.background = edge < 1 ? INK : ''; } else if (!place.done) { document.querySelectorAll('.ph-side,.ph-key').forEach(x => { x.style.opacity = ''; }); place.done = 1; }
  const sh = $('shadow'), k = c.s / 1.6; sh.style.opacity = t > 5.7 && t < 22 ? .8 : 0;
  sh.style.transform = `translate(${(c.x + (180 - c.fx) * c.s - 350 - c.ry * 5) * u}px,${(c.y + (420 - c.fy) * c.s - 350 + 60) * u}px) scale(${1.25 * k},${1.95 * k})`;
}

/* ---- Words ---- */
const L0 = tall ? 84 : 120, big = tall ? 136 : 138;
const LINES = [
  { a: .3, b: 3.3, text: 'Typed it.|Deleted it.|Typed it again.', color: PALE, y: tall ? 110 : 330, each: .75, size: tall ? 126 : 116 },
  { a: 6.45, b: 8.9, text: 'Tap the *W.*' }, { a: 9.1, b: 11.55, text: 'Swipe for|another.' }, { a: 11.8, b: 12.75, text: 'Tap to|*use* it.' }, { a: 12.9, b: 13.85, text: 'You|press *send.*' },
  { a: 14.05, b: 15.6, text: 'Same chat.|*Nine* moods.' },
  { a: 22.3, b: 23.35, text: '*Remembers*|the little things.', color: PALE, size: tall ? 122 : 108 }, { a: 23.55, b: 24.6, text: 'Your own|AI *key.*', color: PALE }, { a: 24.8, b: 25.75, text: '*Never* sends|for you.', color: PALE },
  { a: 26.2, b: 27.75, text: 'Right where|you *chat.*', color: PALE, y: tall ? 1060 : 610, center: 1, size: 130 },
];
function lineOf(l, parent) {
  const el = l.el = make('div', 'line', parent); el.style.fontSize = (l.size || big) * u + 'px'; el.style.color = l.color || INK;
  el.style.left = (l.center ? 0 : l.x ?? L0) * u + 'px'; if (l.center) { el.style.width = '100%'; el.style.textAlign = 'center'; }
  let hot = false; l.words = [];
  l.text.split('|').forEach((row, r) => { const div = make('div', '', el); for (const raw of row.split(/(?<= )/)) {
    const i = make('i', '', make('b', '', div)); if (raw.startsWith('*')) hot = true; if (hot) i.style.color = FLARE; if (raw.slice(1).includes('*')) hot = false; i.textContent = raw.replaceAll('*', ''); l.words.push({ i, r }); } });
  el.style.top = (l.y != null ? l.y * u : tall ? (l.text.includes('|') ? 160 : 240) * u : (H - el.offsetHeight) / 2) + 'px';
}
LINES.forEach(l => lineOf(l, $('lines')));
function words(t, l) {
  const seen = t >= l.a - .05 && t < l.b + .4; l.el.style.visibility = seen ? 'visible' : 'hidden'; if (!seen) return;
  l.words.forEach(({ i, r }, n) => { const a = l.a + (l.each ? r * l.each : n * .06), p = out((t - a) / .6), q = both((t - l.b - n * .025) / .3); i.style.transform = `translateY(${(1 - p) * 118 - q * 118}%) rotate(${(1 - p) * 7}deg)`; });
}

/* ---- Each mode is a world of its own, that opens out of the W ---- */
const WORLDS = [
  { a: 15.95, name: 'Funny', bg: '#ffc53d', ink: INK, soft: '#0b0b0c17' }, { a: 18.15, name: 'Sarcastic', bg: '#4b62ff', ink: '#fff', soft: '#ffffff26' }, { a: 20.15, name: 'Savage', bg: FLARE, ink: INK, soft: '#0b0b0c1f' },
];
WORLDS.forEach((w, n) => {
  const el = w.el = make('div', 'world', $('worlds')); el.style.background = w.bg; w.rows = [];
  const size = (tall ? 330 : 270) * u, count = Math.ceil(H / size) + 1;
  for (let i = 0; i < count; i++) { const p = make('p', '', el); p.textContent = (w.name + ' ').repeat(7); p.style.cssText = `font-size:${size}px;top:${(i - .3) * size}px;color:${w.soft}`; w.rows.push(p); }
  w.line = { a: w.a + .32, b: (WORLDS[n + 1]?.a ?? 21.8) - .3, text: w.name + '.', color: w.ink, size: tall ? 200 : 168, y: tall ? 170 : null }; lineOf(w.line, $('lines'));
});
function worlds(t) {
  const cx = (at.x + (324 - at.fx) * at.s) * u, cy = (at.y + (470 - at.fy) * at.s) * u, far = Math.hypot(Math.max(cx, W - cx), Math.max(cy, H - cy));
  WORLDS.forEach((w, n) => {
    const seen = t >= w.a && t < 22.3 && !(WORLDS[n + 1] && t > WORLDS[n + 1].a + .8); w.el.style.visibility = seen ? 'visible' : 'hidden'; words(t, w.line); if (!seen) return;
    if (w.cx == null || t < w.a + .02) { w.cx = cx; w.cy = cy; }
    const p = glide(span(t, w.a, w.a + .7)); w.el.style.clipPath = p < 1 ? `circle(${p * far * 1.05}px at ${w.cx}px ${w.cy}px)` : '';
    w.rows.forEach((r, i) => { r.style.transform = `translateX(${(i % 2 ? -1 : 1) * (t - w.a) * 150 * u - W * .55}px)`; });
  });
}

/* ---- Bubbles that pile up, then rush into the W ---- */
const CROWD = [['you there?', .25, 200, 850], ['so?', .75, 940, 1010], ['dinner at 8??', 1.25, 250, 1190], ['hello??', 1.5, 900, 1290], ['bro', 1.75, 120, 1340], ['say something', 2, 830, 840], ['?', 2.25, 985, 1500, 1], ['are you coming', 2.5, 300, 1010], ['??', 2.75, 100, 1580, 1], ['I can see you typing', 3, 700, 1160]];
const WIDE = [[1010, 170], [1760, 240], [930, 860], [1770, 800], [860, 500], [1560, 110], [1840, 520], [1180, 1000], [980, 330], [1640, 960]];
CROWD.forEach((b, i) => { const e = b.el = make('div', 'bub' + (b[4] ? ' hot' : ''), $('bubbles')); e.textContent = b[0]; b.z = .8 + ((i * 7) % 5) * .13; e.style.fontSize = 44 * b.z * u + 'px'; if (!tall) [b[2], b[3]] = WIDE[i]; b.w = e.offsetWidth; b.h = e.offsetHeight; });
const flying = make('div', 'bub sent', $('front')); flying.textContent = 'in! see you at 8';
function bubbles(t) {
  $('bubbles').style.visibility = t < 4.6 ? 'visible' : 'hidden';
  if (t < 4.6) CROWD.forEach((b, i) => {
    const p = springAt(t - b[1], .5, 230), suck = Math.pow(span(t, 3.35 + i * .035, 4.05 + i * .035), 2.6), turn = suck * 2.4 + i, r = (1 - suck) * suck * 260 * u;
    const x = mix(b[2] * u + Math.sin(t * .9 + i * 2) * 14 * u, W / 2, suck) + Math.cos(turn) * r, y = mix(b[3] * u - (t - b[1]) * 16 * b.z * u, H * .48, suck) + Math.sin(turn) * r;
    b.el.style.transform = `translate(${x - b.w / 2}px,${y - b.h / 2}px) rotate(${(i % 2 ? 1 : -1) * (4 + suck * 70)}deg) scale(${Math.max(0, p) * (1 - suck)})`; b.el.style.opacity = t < b[1] ? 0 : 1;
  });
  // The sent reply leaves the phone, towards us.
  const f = span(t, 13.02, 13.8); flying.style.visibility = f > 0 && f < 1 ? 'visible' : 'hidden';
  if (f > 0 && f < 1) { const g = f * f, x = mix(tall ? 760 : 1560, tall ? 980 : 1900, g) * u, y = mix(tall ? 1080 : 480, tall ? -260 : -260, g) * u; flying.style.fontSize = 40 * u + 'px'; flying.style.transform = `translate(${x - flying.offsetWidth / 2}px,${y}px) rotate(${-4 - g * 16}deg) scale(${.7 + g * 3.2})`; flying.style.opacity = Math.min(1, f / .08); }
}

/* ---- Rings that run out from a tap ---- */
const TAPS = [[7.75, 324, 470], [12, 226, 492], [13, 328, 734], [14.5, 324, 470], [25.25, 328, 734], [30, 324, 470]], rings = $('rings');
rings.innerHTML = '<circle fill="none"/><circle fill="none"/><circle fill="none"/>';
function ring(t) {
  const hit = TAPS.filter(x => t >= x[0] && t < x[0] + 1.1).pop();
  [...rings.children].forEach((c, i) => { const p = hit ? span(t, hit[0] + i * .09, hit[0] + .85 + i * .09) : 0; if (!p || p >= 1) { c.setAttribute('r', 0); c.setAttribute('stroke-width', 0); return; }
    c.setAttribute('cx', (at.x + (hit[1] - at.fx) * at.s) * u); c.setAttribute('cy', (at.y + (hit[2] - at.fy) * at.s) * u); c.setAttribute('r', out(p) * (760 - i * 150) * u); c.setAttribute('stroke', FLARE); c.setAttribute('stroke-width', (1 - p) * (46 - i * 10) * u); c.setAttribute('opacity', (1 - p) * .85); });
}

/* ---- The W becomes the first letter of the name ---- */
const MARKW = 118.3, MH = 88, WORDW = 676.4, svg = $('intro'), [LEAD, WING] = [...WingmanMark.matchAll(/d="([^"]+)"/g)].map(m => m[1]);
svg.innerHTML = `<defs><clipPath id="slot"><rect width="${W}" height="${H}"/></clipPath></defs><g clip-path="url(#slot)" id="letters">${WingmanLetters.map(d => `<path fill="${PALE}" d="${d}"/>`).join('')}</g><path id="fa" fill="${PALE}" d="${LEAD}"/><path id="fb" fill="${FLARE}" d="${WING}"/>`;
function name(t) {
  svg.style.visibility = t >= 4.7 && t < 6.35 ? 'visible' : 'hidden'; if (t < 4.7 || t >= 6.35) return;
  const settle = both(span(t, 4.75, 5.2)), beat = 1 + .1 * Math.sin(Math.PI * span(t, 4.7, 4.95)), m = M * u / MARKW * beat, k = Math.min(W * .8, H * 1.15) / WORDW, s = mix(m, k, settle), x = mix((W - MARKW * m) / 2, (W - WORDW * k) / 2, settle), y = H * .48 - MH * s / 2;
  for (const id of ['fa', 'fb']) $(id).setAttribute('transform', `translate(${x} ${y}) scale(${s})`);
  svg.querySelector('#slot rect').setAttribute('x', x + MARKW * s * .93);
  [...$('letters').children].forEach((el, i) => { const p = out(span(t, 4.82 + i * .045, 5.25 + i * .045)); el.setAttribute('transform', `translate(${x - (1 - p) * W * .35} ${y}) scale(${s})`); el.style.opacity = p > 0 ? 1 : 0; });
  svg.style.transform = `translateY(${-both(span(t, 5.75, 6.3)) * H}px)`;
}

$('apps').style.top = (tall ? 760 : 320) * u + 'px';
Object.assign($('end').style, tall ? { left: 0, width: '100%', top: 330 * u + 'px' } : { left: 90 * u + 'px', width: 960 * u + 'px', top: 300 * u + 'px' });

window.seek = t => {
  P.tick(t); place(t); worlds(t); bubbles(t); ring(t); name(t);
  if (t > 22 && t < 24.65) panes(t < 23.75 ? 0 : 1, t < 23.75 ? t - 22.1 : t - 23.75); else panes(-1, 0);
  // The black lifts like a curtain, and comes back down.
  const lift = both(span(t, 5.75, 6.3)), fall = both(span(t, 21.7, 22.15)), ink = t < 14 ? 1 - lift : fall, g = $('ink');
  g.style.height = ink * (H + 10) + 'px'; g.style.borderRadius = ink < 1 ? `0 0 ${110 * u}px ${110 * u}px` : 0; g.style.visibility = ink > 0 ? 'visible' : 'hidden';
  document.querySelectorAll('.glow').forEach((e, i) => { e.style.transform = `translate(${Math.sin(t * .6 + i) * 90 * u}px,${Math.cos(t * .5 + i * 2) * 90 * u}px)`; e.style.opacity = i > 1 ? (t > 4 && t < 6.4 ? 0 : .8) : 1; });
  LINES.forEach(l => words(t, l));
  [...$('apps').children].forEach((el, i) => { const p = springAt(t - 26 - i * .16, .5, 170), q = both((t - 27.7 - i * .04) / .3); el.style.transform = `translateY(${(1 - p) * 260 * u - q * 200 * u}px) rotateY(${(1 - p) * -200}deg) rotateZ(${Math.sin(t * 2 + i) * 3}deg) scale(${1 - q * .5})`; el.style.opacity = clamp((t - 26 - i * .16) / .1) * (1 - q); });
  $('end').style.visibility = t >= 28 ? 'visible' : 'hidden';
  if (t >= 28) [...$('end').children].forEach((k, i) => { const a = [28.05, 28.45, 29, 29.45][i], p = i === 2 ? springAt(t - a, .5, 220) : out((t - a) / .7); k.style.transform = i === 2 ? `scale(${.6 + .4 * p})` : `translateY(${(1 - p) * 80 * u}px)`; k.style.opacity = clamp((t - a) / .2); });
};
// At the end the button offers one last reply.
P.queue.push({ t: 30, fn: () => { P.press(); const old = WingmanModes[0].replies; P.replies = () => ['for you? always', 'depends, what for', 'free after 7']; P.write(.55); } }); P.queue.sort((a, b) => a.t - b.t);
window.LENGTH = LENGTH; window.phone = P; window.ready = Promise.all([400, 500, 600].map(w => document.fonts.load(w + ' 20px Archivo'))).then(() => { document.querySelectorAll('.line').forEach(() => 0); CROWD.forEach(b => { b.w = b.el.offsetWidth; b.h = b.el.offsetHeight; }); if (!tall) for (const l of [...LINES, ...WORLDS.map(w => w.line)]) if (l.y == null) l.el.style.top = (H - l.el.offsetHeight) / 2 + 'px'; });
if (!navigator.webdriver) ready.then(() => { const t0 = performance.now(); const f = n => { const t = (n - t0) / 1000; seek(Math.min(t, LENGTH)); if (t < LENGTH) requestAnimationFrame(f); }; requestAnimationFrame(f); });
