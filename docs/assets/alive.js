/* The W at the top, alive as in the app: it looks where you point, and whirls when swiped. The first touch turns it into the puppy, which plays when it is poked, likes to be stroked and turns its back when it has had enough. Left alone it is the W again. */
(() => {
  const box = document.querySelector('#alive'), mood = document.querySelector('#mood'), canvas = box.querySelector('canvas'); if (matchMedia('(prefers-reduced-motion: reduce)').matches) { mood.textContent = ''; return; }
  const { REST, TILT } = Mark3D, ALONE = 25, LONG = 30000, ROOM = 1.45, TALL = .963, SMALL = .1, LOWER = .09, ASIDE = 13, TURN = Math.PI * 2, clamp = (v, a, b) => Math.min(b, Math.max(a, v));
  class Spring { constructor(k, d, v = 0) { this.k = k; this.d = d; this.v = this.goal = v; this.s = 0; } step(dt) { this.s += ((this.goal - this.v) * this.k - this.s * this.d) * dt; this.v += this.s * dt; } }
  const yaw = new Spring(26, 5.6, REST), behind = new Spring(60, 11, REST), tilt = new Spring(45, 8, TILT), roll = new Spring(60, 7), hop = new Spring(170, 9), squash = new Spring(260, 11), halves = [0, 1].map(() => ({ x: new Spring(170, 9), y: new Spring(170, 9), lean: new Spring(120, 8), flip: new Spring(40, 6.5) })), all = [yaw, behind, tilt, roll, hop, squash, ...halves.flatMap(h => Object.values(h))];
  let mark, look = null, pokes = 0, last = 0, sulk = 0, drag = null, seen = true, running = false, before = 0, clock = 0, awake = 0, turns = 0, pup = null, wanted = false, taken = false, touched = 0, dizzy = 0, stroked = 0, trick = 0, moved = -9e9, late = 0, sharp = Math.min(devicePixelRatio || 1, 2); const later = [];
  /** Pixels for one unit of the shape, as large as it is now. The puppy is a little smaller and lower, to leave room for what it says. */
  const unit = () => box.clientHeight * TALL * (1 - SMALL * (pup?.shape || 0)) / 150;
  const say = t => { if (mood.textContent !== t) mood.textContent = t; };

  // -- What the puppy says, in a bubble out of its mouth: at every touch the next thing the app can do.
  const bubble = document.querySelector('#bubble'), words = bubble.querySelector('p'), sky = bubble.querySelector('g'), drops = [...bubble.querySelectorAll('i')], DROPS = [[.42, .4], [.68, .66], [.97, 1]];
  const FEATS = ['Woof! Stuck on a reply? *I write it for you*', 'I read the open chat, so *my reply fits it*', 'I write *just like you*, in your own language', "Don't like a reply? *Swipe up* for another", 'Funny, savage, polite: I know *nine styles*', 'I live in *WhatsApp, WA Business and Telegram*', 'I remember *plans, names and running jokes*', 'Nothing is ever sent *without your tap*', 'Your chat history *stays on your phone*', 'I skip *passwords and one-time codes*', 'Switch it on, and I *suggest before you ask*', 'I run on *your own AI key*, even a free one', '*No account, no server.* Just me'];
  let feat = 0, saidAt = -9, hush = 0, out = 0;
  const tell = () => {
    say(''); hush = clock + 6; if (clock - saidAt < .8 && out > .5) return; // poked quickly, it finishes its sentence first
    const open = bubble.classList.contains('on'); saidAt = clock; bubble.style.setProperty('--wait', open ? '0ms' : '350ms');
    let hot = false, n = 0; words.style.width = ''; words.replaceChildren(...FEATS[feat++ % FEATS.length].split('*').flatMap(part => { const all = part.split(/(?<= )/).filter(Boolean).map(w => { const e = document.createElement('span'); e.textContent = w; e.style.setProperty('--n', n++); if (!hot) return e; const b = document.createElement('b'); b.append(e); return b; }); hot = !hot; return all; }));
    puff(); setTimeout(() => pup?.for('talk', n * .075 + .2), open ? 0 : 350); bubble.classList.add('on');
  };
  /** A cloud as wide as the words: round puffs along the rim of a soft bar. */
  let puffs = [];
  const puff = () => {
    const all = [...words.querySelectorAll('span')], left = Math.min(...all.map(e => e.offsetLeft)), right = Math.max(...all.map(e => e.offsetLeft + e.offsetWidth)), pad = parseFloat(getComputedStyle(words).paddingLeft);
    words.style.width = Math.ceil(right - left + pad * 2 + 1) + 'px'; const w = words.offsetWidth, h = words.offsetHeight, many = 2 * Math.round((w + h) / h * 1.75), make = n => document.createElementNS('http://www.w3.org/2000/svg', n), body = make('rect');
    for (const [k, v] of Object.entries({ x: 0, y: 0, width: w, height: h, rx: h / 2 })) body.setAttribute(k, v);
    // Set at even steps along the rim, large and small in turn.
    const flat = w - h, rim = 2 * flat + Math.PI * h; puffs = Array.from({ length: many }, (_, i) => {
      const size = h * (i % 2 ? .25 : .33) * (1 + .1 * Math.sin(i * 5)), r = h / 2 - size * .62; let d = (i + .5) / many * rim, x, y; const bend = (cx, from) => { const a = from + d / (h / 2); x = cx + Math.cos(a) * r; y = h / 2 + Math.sin(a) * r; };
      if (d < flat) { x = h / 2 + d; y = h / 2 - r; } else if ((d -= flat) < Math.PI * h / 2) bend(w - h / 2, -Math.PI / 2); else if ((d -= Math.PI * h / 2) < flat) { x = w - h / 2 - d; y = h / 2 + r; } else { d -= flat; bend(h / 2, Math.PI / 2); }
      const e = make('circle'); e.setAttribute('cx', x); e.setAttribute('cy', y); return { e, size, at: i * 1.7 }; });
    sky.replaceChildren(body, ...puffs.map(p => p.e)); breathe(true);
  };
  let breath = 0; const breathe = now => { if (!now && clock - breath < .07) return; breath = clock; puffs.forEach(p => p.e.setAttribute('r', (p.size * (1 + .07 * Math.sin(clock * 2.1 + p.at))).toFixed(2))); };
  /** It steps aside and turns while it talks, so that the drops leave its mouth beside its face. */
  const talking = () => out * out * (3 - 2 * out), aside = () => ASIDE * talking();
  /** The drops hang on a bow from the mouth to the bubble and follow the head. */
  const float = dt => {
    const on = clock < hush && pup.on; if (!on) bubble.classList.remove('on'); if (!on && !out) return; out = clamp(out + (on ? dt / .4 : -dt / .25), 0, 1);
    breathe(); const u = unit(), [x, y] = [(pup.lips[0] - aside()) * u, pup.lips[1] * u - LOWER * box.clientHeight], to = [38 * u, .19 * box.clientHeight], by = [Math.max(x + 40 * u, 62 * u), y];
    drops.forEach((d, i) => { const [q, size] = DROPS[i], k = clamp(out * 2.2 - i * .6, 0, 1), at = q * k, p = n => [x, y][n] * (1 - at) ** 2 + 2 * by[n] * at * (1 - at) + to[n] * at * at; d.style.opacity = Math.min(1, k * 2); d.style.transform = `translate(${p(0).toFixed(1)}px, ${(-p(1) + Math.sin(clock * 2.2 + i) * 2).toFixed(1)}px) scale(${(size * k * (1 + .5 * Math.sin(k * Math.PI))).toFixed(3)})`; });
  };

  /* The sounds of the app, all in one small file, unpacked before they are needed. If it does not arrive, the next touch asks again. */
  const CUES = { boop: [0.12, 0.197], giggle: [0.437, 0.517], huff: [1.075, 0.46], whirl: [1.655, 0.617], dizzy: [2.392, 0.947], sigh: [3.459, 0.597], wee: [4.18, 0.74] }; let player = null, sounds = null, swipes = [];
  const fetchSounds = () => sounds ||= fetch('assets/w-sounds.mp3?v=2a4a1785').then(r => r.ok ? r.arrayBuffer() : Promise.reject()).then(b => new Promise((ok, no) => { new (window.OfflineAudioContext || window.webkitOfflineAudioContext)(1, 1, 44100).decodeAudioData(b, ok, no); })).catch(() => { sounds = null; });
  /** A browser lets a page make a sound only from a touch on, and may put the player to sleep again, so every touch wakes it. */
  const unlock = () => { fetchSounds(); try { player ||= new (window.AudioContext || window.webkitAudioContext)(); } catch { return null; } return player.state === 'running' ? null : player.resume().catch(() => {}); };
  for (const what of ['pointerdown', 'pointerup', 'keydown']) addEventListener(what, unlock, { passive: true });
  const play = (name, pitch = 1, wait = 0) => {
    const asked = performance.now(); Promise.all([fetchSounds(), unlock()]).then(([all]) => {
      if (!all || !player || performance.now() - asked > 900) return; // too late, it would belong to nothing
      const s = player.createBufferSource(); s.buffer = all; s.playbackRate.value = pitch; s.connect(player.destination); s.start(player.currentTime + wait, ...CUES[name]);
    });
  };

  // After a swipe it coasts: the push of .14 has to stay under the brake of the spring (5.6 / 26), or it would never stop.
  const step = dt => {
    clock += dt; const sulking = clock < sulk; if (sulk && !sulking) { sulk = 0; pokes = 0; if (!pup?.on) say('Friends again'); if (pup?.on) pup.for('pant', 1.2); play('sigh', 1.1); }
    for (let i = later.length; i--;) if (clock >= later[i].at) later.splice(i, 1)[0].act();
    if (wanted && pup && !pup.here && clock >= sulk) { wanted = false; touched = clock; say(''); change(); }
    if (pup?.on && !pup.changing && !drag && clock - touched > ALONE) change();
    const t = pup ? pup.shape : 0, front = REST + (Mark3D.PUPPY_REST - REST) * t + .3 * talking(), own = 1 - t * .7; // a puppy looks with its head, the W has to turn all of itself
    if (!sulking) turns = Math.round((yaw.v - front) / TURN) * TURN; const rest = turns + front; // its back stays its back, however far it swings
    if (!drag) { yaw.goal = sulking ? rest + Math.PI * .92 : look && Math.abs(yaw.s) < 7 ? turns + front * t + look.x * .75 * own : Math.abs(yaw.s) > 7 ? yaw.v + yaw.s * .14 : rest + Math.sin(clock * .8) * .10 * own; }
    behind.goal = yaw.v; tilt.goal = TILT + (Mark3D.PUPPY_TILT - TILT) * t + (look && !sulking ? look.y * .28 * own : 0) + (sulking ? .14 : 0); roll.goal = sulking ? .07 : Math.sin(clock * .6) * .02; hop.goal = Math.sin(clock * 1.5) * 1.8 * (1 - t);
    for (let i = 0; i < 2; i++) all.forEach(s => s.step(dt / 2)); if (pup) { pup.feel(sulking ? 'sulking' : clock < dizzy ? 'dizzy' : clock < stroked ? 'stroked' : '', look); pup.s.headTurn.goal += .22 * talking(); pup.step(dt, hop.s); }
  };
  // Full speed only while something happens. Where even that is too much for the phone, the picture gets coarser instead of slower.
  const calm = () => !drag && Math.abs(yaw.s) < 1 && Math.abs(hop.s) < 14 && clock - saidAt > 2 && performance.now() - moved > 400 && !(pup && (pup.changing || pup.sparks.length || pup.flip || pup.s.wag.v > 1));
  const judge = gap => { if (sharp <= .75 || document.documentElement.dataset.turn) return; late = gap > 25 ? late + 1 : Math.max(0, late - 1); if (late > 24) { late = 0; sharp = Math.max(.75, sharp * .75); fit(); } };
  const fit = () => mark?.size(Math.round(canvas.clientWidth * sharp), Math.round(canvas.clientHeight * sharp));
  const frame = now => {
    if (calm()) { if (now - before < 30) { requestAnimationFrame(frame); return; } } else judge(now - before);
    const dt = Math.min(.034, (now - before) / 1000 || .016); before = now; step(dt);
    const f = h => ({ x: h.x.v, y: h.y.v, lean: h.lean.v, flip: h.flip.v }), h = canvas.height;
    const how = { yaw: yaw.v, behind: behind.v, tilt: tilt.v, roll: roll.v, hop: hop.v, squash: squash.v, lead: f(halves[0]), wing: f(halves[1]) }, bright = document.documentElement.dataset.theme === 'light';
    mark.draw({ ...(pup?.here ? { puppy: pup.pose({ ...how, hopSpeed: hop.s }) } : { places: Mark3D.pose(how) }), glow: pup?.shine(bright), cover: bright ? 1 : 0, x: canvas.width / 2 - aside() * unit() * h / canvas.clientHeight, y: h * (.5 + LOWER / ROOM * (pup?.shape || 0)), tall: h / ROOM * TALL * (1 - SMALL * (pup?.shape || 0)), gaze: look ? [look.x, look.y] : [Math.sin(clock * .7), 0] });
    if (pup) float(dt);
    // Left alone for a while, it holds still and costs nothing. The puppy first turns back into the W.
    if (seen && !document.hidden && (now < awake || pup?.here)) requestAnimationFrame(frame); else running = false;
  };
  const wake = (ms = 15000) => { if (!mark) return; awake = Math.max(awake, performance.now() + ms); if (!running && seen) { running = true; before = performance.now(); requestAnimationFrame(frame); } };

  // -- The puppy. It comes with the first touch, or as soon as it is there.
  const after = (seconds, act) => later.push({ at: clock + seconds, act });
  const change = () => { pokes = 0; stroked = 0; for (const h of halves) for (const s of Object.values(h)) s.goal = 0; hush = 0; if (!pup.on) dispatchEvent(new Event('wingman-puppy')); pup.change(); wake(4000); };
  const happens = what => { const mine = clock - touched < 3; // what it does by itself it does quietly
    if (what === 'leap') { squash.s -= pup.on ? 6 : 2; if (mine) play('whirl', 1.1); } else { squash.s += pup.on ? 4.6 : 3.4; if (!pup.on) say('Touch the W'); else tell(); if (mine) play('giggle', 1.1); } };
  const jump = by => { hop.s = Math.min(430, hop.s + by); squash.s -= 2.6; pup.flap(14); after(.42, () => { squash.s += 2.6; pup.flap(-6); }); };
  /** Tells whether this touch was for the change. */
  const first = () => { touched = clock; if (pup?.on) return false; if (pup?.changing) { wanted = true; return false; } // on its way back: it turns round as soon as it is there
    if (!pup) { wanted = true; fetchPuppy(); return false; } say(''); change(); return true; };
  const pet = (x, y) => {
    if (pup.changing) { pup.glitter(); squash.s += 1.6; play('boop', 1.25); return; }
    tell(); if (clock < sulk) { roll.s += x > 0 ? 1.4 : -1.4; play('huff', .92); return; }
    pokes = clock - last < 1.1 ? pokes + 1 : 1; last = clock; if (pokes >= 6) { sulk = clock + 3.2; squash.s += 3; play('huff'); return; }
    const pitch = 1.02 + Math.random() * .12; squash.s += 1.6; pup.for('glad', 1.4);
    if (y < -24) { pup.paw(); hop.s += 40; play('giggle', pitch); }
    else if (Math.abs(x - 24 * Math.sin(yaw.v + pup.s.headTurn.v)) < 11 && y > -6 && y < 19) { pup.blinkAt = pup.time; pup.s.headNod.s += 3; after(.3, () => pup.shake()); play('boop', 1.3); }
    else {
      const n = trick++ % 3; if (n === 0) { pup.bark(); hop.s += 60; after(.3, () => pup.bark()); play('boop', pitch); } else if (n === 1) { after(.1, () => jump(200)); pup.for('pant', 1); play('giggle', pitch); } else { pup.for('smile', .9); pup.bank(x > 0 ? .3 : -.3, .9); pup.shake(); play('giggle', pitch); }
    }
  };
  const flick = () => { if (!pup?.on || pup.changing || clock < sulk) return; jump(330); pup.somersault(); play('wee', 1.05); tell(); };

  const poke = right => {
    if (clock < sulk) { roll.s += right ? 1.4 : -1.4; say('It needs a minute'); play('huff', .92); return; }
    pokes = clock - last < 1.1 ? pokes + 1 : 1; last = clock; const h = halves[right ? 1 : 0], away = right ? 1 : -1;
    if (pokes >= 6) { sulk = clock + 3.2; squash.s += 3; say('Too much. It turned its back'); play('huff'); return; }
    squash.s += 3.6; hop.s += 95; h.x.s += 120 * away; h.lean.s += 3.2 * away; roll.s -= .9 * away; if (pokes % 3 === 0) { h.flip.goal += TURN * away; hop.s += 70; } play(pokes % 3 === 2 ? 'giggle' : 'boop', (right ? 1.06 : .96) + pokes * .04); say(['Hey', 'That tickles', 'Now swipe it', 'Okay, okay', 'Careful'][pokes - 1]);
  };
  addEventListener('pointermove', e => { if (e.pointerType === 'touch' && !drag || !seen) return; moved = performance.now(); const r = box.getBoundingClientRect(); look = { x: clamp((e.clientX - r.left - r.width / 2) / (innerWidth * .5), -1, 1), y: clamp((e.clientY - r.top - r.height / 2) / (innerHeight * .5), -1, 1) }; wake(); }, { passive: true });
  document.documentElement.addEventListener('pointerleave', () => { look = null; });
  box.addEventListener('pointerdown', e => { drag = { x: e.clientX, y: e.clientY, at: e.clientX, up: 0, t: performance.now(), from: performance.now(), v: 0, moved: false, way: 0, strokes: 0 }; taken = first(); box.setPointerCapture(e.pointerId); if (!taken) squash.s += 1.2; wake(LONG); });
  box.addEventListener('pointermove', e => { if (!drag) return; const dx = e.clientX - drag.at, t = performance.now(), dt = Math.max(4, t - drag.t) / 1000; drag.at = e.clientX; drag.t = t; drag.up = drag.y - e.clientY; const way = Math.abs(dx) > 1 ? Math.sign(dx) : 0; if (way) { if (drag.way && way !== drag.way) drag.strokes++; drag.way = way; } if (drag.strokes > 1 && pup?.on && !pup.changing) { if (clock > stroked) { tell(); play('giggle', .95); } stroked = clock + .9; } if (Math.abs(e.clientX - drag.x) > 8) drag.moved = true; if (drag.moved) { const turn = dx / box.clientWidth * (clock < stroked ? 1.2 : 5); yaw.v += turn; yaw.goal = yaw.v; yaw.s = 0; drag.v = drag.v * .5 + turn / dt * .5; } });
  /** at: whether it was touched at a place, and not with a key. */
  const tap = (e, at = true) => { const r = box.getBoundingClientRect();
    const k = 1 / unit(), low = r.top + r.height * (.5 + LOWER); if (pup?.here) pet(at ? (e.clientX - r.left - r.width / 2) * k + aside() : 0, at ? (low - e.clientY) * k : 30); else poke(at ? e.clientX > r.left + r.width / 2 : Math.random() > .5);
  };
  const letGo = e => { const up = drag && drag.up > (e.type === 'pointercancel' ? 6 : 36) && // the page takes a swipe over early, to scroll
    drag.up > Math.abs(drag.at - drag.x) * 1.5; if (up) { box.swiped = true; if (!taken) flick(); } else if (drag?.moved && clock > stroked) { yaw.s = clamp(drag.v * 1.6, -34, 34); if (Math.abs(yaw.s) > 9) {
    hop.s += 60; play('wee', clamp(.88 + Math.abs(yaw.s) * .005, .92, 1.05)); swipes = [...swipes.filter(t => clock - t < 5), clock];
    if (swipes.length > 3) { swipes = []; roll.s += 5; dizzy = clock + 1.8; if (pup?.on) tell(); else say('Dizzy now'); play('dizzy', 1, .7); } else if (pup?.on) tell(); else say('Wheee');
  } else if (!taken && e.type === 'pointerup') { // a tap that slipped, or a slow turn
    if (performance.now() - drag.from < 350) tap(e); else { if (pup?.on && !pup.changing) tell(); play('whirl', .95); }
  } } drag = null; };
  box.addEventListener('pointerup', letGo); box.addEventListener('pointercancel', letGo);
  box.addEventListener('click', e => { if (box.swiped) { box.swiped = false; return; } if (!e.detail) taken = first(); wake(LONG);
    if (taken) { taken = false; play('boop', 1.1); return; } // here a browser lets it make its first sound
    tap(e, !!e.detail); });
  box.addEventListener('pointerup', () => 0); box.addEventListener('pointermove', () => { if (drag?.moved) box.swiped = true; }); box.addEventListener('pointerdown', () => { box.swiped = false; });

  /** Its shape is packed, because a server sends a file like this as it is. A browser that cannot unpack it keeps the W. */
  let coming = null; const fetchPuppy = () => { if (coming || !mark || !window.DecompressionStream) return; coming = Promise.all([
    fetch('assets/puppy.bin?v=b3dabd1c').then(r => r.ok ? new Response(r.body.pipeThrough(new DecompressionStream('gzip'))).arrayBuffer() : Promise.reject()),
    new Promise((ok, no) => { const s = document.createElement('script'); s.src = 'assets/puppy.js?v=c5a9fcb8'; s.onload = ok; s.onerror = no; document.head.append(s); }),
  ]).then(([b]) => mark && new Mark3D.Puppy(mark, b, happens).ready()).then(p => { if (!mark || !p) return; pup = p; if (wanted) wake(LONG); }).catch(() => { coming = null; }); };

  // The light of the page changes, and it jumps as the wave comes by.
  addEventListener('wingman-theme', () => { if (!mark || !seen) return; wake(4000); after(.3, () => { squash.s -= 2; if (pup?.on) { if (!pup.changing) { jump(120); pup.for('smile', .7); pup.shake(); } } else { hop.s += 90; halves.forEach((h, i) => { h.flip.goal += TURN * (i ? 1 : -1); }); } }); });

  const start = () => fetch('assets/mark.bin?v=4bade651').then(r => r.ok ? r.arrayBuffer() : Promise.reject()).then(b => {
    mark = new Mark3D(canvas, b); addEventListener('resize', () => { fit(); wake(400); }); fit(); yaw.v = REST - 1.6; behind.v = REST - 2.1; hop.s = 60; wake(); requestAnimationFrame(() => box.classList.add('on'));
    const line = navigator.connection; if (!line?.saveData && !/2g|3g/.test(line?.effectiveType)) setTimeout(() => { fetchSounds(); fetchPuppy(); }, 200);
    canvas.addEventListener('webglcontextlost', () => { mark = pup = null; box.classList.remove('on'); bubble.classList.remove('on'); drops.forEach(d => { d.style.opacity = 0; }); });
    new IntersectionObserver(([x]) => { seen = x.isIntersecting; if (seen) wake(); }).observe(box);
  }).catch(() => { mood.textContent = ''; });
  if (document.readyState === 'complete') start(); else addEventListener('load', start);
})();
