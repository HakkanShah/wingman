/* The W at the top, alive as in the app: it looks where you point, hops when poked, whirls when swiped, and turns its back when it has had enough. */
(() => {
  const box = document.querySelector('#alive'), mood = document.querySelector('#mood'), canvas = box.querySelector('canvas'); if (matchMedia('(prefers-reduced-motion: reduce)').matches) { mood.textContent = ''; return; }
  const { REST, TILT } = Mark3D, TURN = Math.PI * 2, clamp = (v, a, b) => Math.min(b, Math.max(a, v));
  class Spring { constructor(k, d, v = 0) { this.k = k; this.d = d; this.v = this.goal = v; this.s = 0; } step(dt) { this.s += ((this.goal - this.v) * this.k - this.s * this.d) * dt; this.v += this.s * dt; } }
  const yaw = new Spring(26, 5.6, REST), behind = new Spring(60, 11, REST), tilt = new Spring(45, 8, TILT), roll = new Spring(60, 7), hop = new Spring(170, 9), squash = new Spring(260, 11), halves = [0, 1].map(() => ({ x: new Spring(170, 9), y: new Spring(170, 9), lean: new Spring(120, 8), flip: new Spring(40, 6.5) })), all = [yaw, behind, tilt, roll, hop, squash, ...halves.flatMap(h => Object.values(h))];
  let mark, look = null, pokes = 0, last = 0, sulk = 0, drag = null, seen = true, running = false, before = 0, clock = 0, awake = 0, rest = REST;
  const say = t => { if (mood.textContent !== t) mood.textContent = t; };

  /* The sounds of the app, all in one small file. A browser lets a page make a sound only from a tap on, so the player is made then. */
  const CUES = { boop: [0.12, 0.197], giggle: [0.437, 0.517], huff: [1.075, 0.46], whirl: [1.655, 0.617], dizzy: [2.392, 0.947], sigh: [3.459, 0.597], wee: [4.18, 0.74] }; let file = null, player = null, sounds = null, swipes = [];
  const play = (name, pitch = 1, wait = 0) => {
    if (!file) return; try { player ||= new (window.AudioContext || window.webkitAudioContext)(); } catch { return; } if (player.state !== 'running') player.resume();
    sounds ||= file.then(b => player.decodeAudioData(b)); const asked = performance.now();
    sounds.then(all => { if (performance.now() - asked > 400) return; const s = player.createBufferSource(); s.buffer = all; s.playbackRate.value = pitch; s.connect(player.destination); s.start(player.currentTime + wait, ...CUES[name]); }).catch(() => {});
  };

  // After a swipe it coasts: the push of .14 has to stay under the brake of the spring (5.6 / 26), or it would never stop.
  const step = dt => {
    clock += dt; const sulking = clock < sulk; if (sulk && !sulking) { sulk = 0; pokes = 0; say('Friends again'); play('sigh', 1.1); }
    if (!sulking) rest = REST + Math.round((yaw.v - REST) / TURN) * TURN; // its back stays its back, however far it swings
    if (!drag) { yaw.goal = sulking ? rest + Math.PI * .92 : look && Math.abs(yaw.s) < 7 ? rest - REST + look.x * .75 : Math.abs(yaw.s) > 7 ? yaw.v + yaw.s * .14 : rest + Math.sin(clock * .8) * .10; }
    behind.goal = yaw.v; tilt.goal = TILT + (look && !sulking ? look.y * .28 : 0) + (sulking ? .14 : 0); roll.goal = sulking ? .07 : Math.sin(clock * .6) * .02; hop.goal = Math.sin(clock * 1.5) * 1.8;
    for (let i = 0; i < 2; i++) all.forEach(s => s.step(dt / 2));
  };
  const frame = now => {
    const dt = Math.min(.034, (now - before) / 1000 || .016); before = now; step(dt);
    const f = h => ({ x: h.x.v, y: h.y.v, lean: h.lean.v, flip: h.flip.v }), h = canvas.height;
    mark.draw({ places: Mark3D.pose({ yaw: yaw.v, behind: behind.v, tilt: tilt.v, roll: roll.v, hop: hop.v, squash: squash.v, lead: f(halves[0]), wing: f(halves[1]) }), x: canvas.width / 2, y: h / 2, tall: h * .83, gaze: look ? [look.x, look.y] : [Math.sin(clock * .7), 0] });
    // Left alone for a while, it holds still and costs nothing.
    if (seen && !document.hidden && now < awake) requestAnimationFrame(frame); else running = false;
  };
  const wake = (ms = 15000) => { if (!mark) return; awake = Math.max(awake, performance.now() + ms); if (!running && seen) { running = true; before = performance.now(); requestAnimationFrame(frame); } };

  const poke = right => {
    if (clock < sulk) { roll.s += right ? 1.4 : -1.4; say('It needs a minute'); play('huff', .92); return; }
    pokes = clock - last < 1.1 ? pokes + 1 : 1; last = clock; const h = halves[right ? 1 : 0], away = right ? 1 : -1;
    if (pokes >= 6) { sulk = clock + 3.2; squash.s += 3; say('Too much. It turned its back'); play('huff'); return; }
    squash.s += 3.6; hop.s += 95; h.x.s += 120 * away; h.lean.s += 3.2 * away; roll.s -= .9 * away; if (pokes % 3 === 0) { h.flip.goal += TURN * away; hop.s += 70; } play(pokes % 3 === 2 ? 'giggle' : 'boop', (right ? 1.06 : .96) + pokes * .04); say(['Hey', 'That tickles', 'Now swipe it', 'Okay, okay', 'Careful'][pokes - 1]);
  };
  addEventListener('pointermove', e => { if (e.pointerType === 'touch' && !drag || !seen) return; const r = box.getBoundingClientRect(); look = { x: clamp((e.clientX - r.left - r.width / 2) / (innerWidth * .5), -1, 1), y: clamp((e.clientY - r.top - r.height / 2) / (innerHeight * .5), -1, 1) }; wake(); }, { passive: true });
  document.documentElement.addEventListener('pointerleave', () => { look = null; });
  box.addEventListener('pointerdown', e => { drag = { x: e.clientX, at: e.clientX, t: performance.now(), v: 0, moved: false }; box.setPointerCapture(e.pointerId); squash.s += 1.2; wake(); });
  box.addEventListener('pointermove', e => { if (!drag) return; const dx = e.clientX - drag.at, t = performance.now(), dt = Math.max(4, t - drag.t) / 1000; drag.at = e.clientX; drag.t = t; if (Math.abs(e.clientX - drag.x) > 8) drag.moved = true; if (drag.moved) { const turn = dx / box.clientWidth * 5; yaw.v += turn; yaw.goal = yaw.v; yaw.s = 0; drag.v = drag.v * .5 + turn / dt * .5; } });
  const letGo = () => { if (drag?.moved) { yaw.s = clamp(drag.v * 1.6, -34, 34); if (Math.abs(yaw.s) > 9) {
    hop.s += 60; play('wee', clamp(.88 + Math.abs(yaw.s) * .005, .92, 1.05)); swipes = [...swipes.filter(t => clock - t < 5), clock];
    if (swipes.length > 3) { swipes = []; roll.s += 5; say('Dizzy now'); play('dizzy', 1, .7); } else say('Wheee');
  } } drag = null; };
  box.addEventListener('pointerup', letGo); box.addEventListener('pointercancel', letGo);
  box.addEventListener('click', e => { const r = box.getBoundingClientRect(); if (box.swiped) { box.swiped = false; return; } poke(e.detail ? e.clientX > r.left + r.width / 2 : Math.random() > .5); wake(); });
  box.addEventListener('pointerup', () => 0); box.addEventListener('pointermove', () => { if (drag?.moved) box.swiped = true; }); box.addEventListener('pointerdown', () => { box.swiped = false; });

  const start = () => fetch('assets/mark.bin?v=4bade651').then(r => r.ok ? r.arrayBuffer() : Promise.reject()).then(b => {
    const fit = () => { const k = Math.min(devicePixelRatio || 1, 2); mark.size(Math.round(canvas.clientWidth * k), Math.round(canvas.clientHeight * k)); wake(400); };
    mark = new Mark3D(canvas, b); addEventListener('resize', fit); fit(); yaw.v = REST - 1.6; behind.v = REST - 2.1; hop.s = 60; wake(); requestAnimationFrame(() => box.classList.add('on'));
    if (!navigator.connection?.saveData) (window.requestIdleCallback || setTimeout)(() => { file = fetch('assets/w-sounds.mp3?v=2a4a1785').then(r => r.arrayBuffer()); file.catch(() => {}); });
    canvas.addEventListener('webglcontextlost', () => { mark = null; box.classList.remove('on'); });
    new IntersectionObserver(([x]) => { seen = x.isIntersecting; if (seen) wake(); }).observe(box);
  }).catch(() => { mood.textContent = ''; });
  if (document.readyState === 'complete') start(); else addEventListener('load', start);
})();
