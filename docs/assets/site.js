(() => {
  const $ = s => document.querySelector(s), still = matchMedia('(prefers-reduced-motion: reduce)').matches;
  /** Runs once, a little before the element comes into sight. */
  const near = (el, fn, rootMargin = '1400px 0px') => new IntersectionObserver((x, o) => { if (x.some(y => y.isIntersecting)) { o.disconnect(); fn(); } }, { rootMargin }).observe(el);

  /* The download buttons lead to the newest release. When GitHub answers, they start the download itself. */
  const newest = () => fetch('https://api.github.com/repos/HakkanShah/wingman/releases/latest').then(r => r.ok ? r.json() : Promise.reject()).then(r => {
    const apk = r.assets.find(a => a.name.endsWith('.apk')); if (!apk || !apk.browser_download_url.startsWith('https://github.com/HakkanShah/wingman/')) return;
    document.querySelectorAll('[data-download]').forEach(a => { a.href = apk.browser_download_url; });
    document.querySelectorAll('[data-version]').forEach(p => { p.textContent = `Version ${r.tag_name.replace(/^v/, '')}, ${(apk.size / 1e6).toFixed(1)} MB`; });
  }).catch(() => {});
  if (document.readyState === 'complete') newest(); else addEventListener('load', newest);

  /* The chat you can try */
  const room = el => el.parentNode.clientWidth / 384;
  const fit = () => { const k = Math.min(.94, innerWidth > 900 ? Math.max(.72, (innerHeight - 130) / 804) : 1); $('#demo').style.setProperty('--scale', Math.min(k, room($('#demo'))).toFixed(3)); };
  fit(); let wide = innerWidth; addEventListener('resize', () => { if (innerWidth > 900 || innerWidth !== wide) { wide = innerWidth; fit(); } });
  const phone = new Phone($('#demo')), e = phone.el, hint = t => { if ($('#hint').textContent !== t) $('#hint').textContent = t; };
  const QUESTION = 'dinner at 8 tonight? that new place', now = () => performance.now() / 1000;
  let done = false, visible = true, touched = false;
  const act = fn => { phone.tick(now()); touched = true; fn(); wake(); };
  const start = () => { phone.clear(); done = false; phone.say('you', 'hey, reached home?'); phone.say('me', 'yes just now'); phone.after(touched ? .3 : .9, () => phone.say('you', QUESTION)); };
  phone.root.querySelector('[data-do=pen]').hidden = true; phone.root.querySelector('[data-do=pen]').style.display = 'none';
  const keys = [e.reply, e.send, ...e.tools.children];
  phone.on.kind = k => {
    e.reply.tabIndex = k === 'reply' ? 0 : -1; [...e.tools.children].forEach(b => { b.tabIndex = k === 'wheel' ? 0 : -1; });
    e.w.setAttribute('aria-label', k === 'button' ? 'Wingman, suggest a reply' : 'Change the mode');
    if (k === 'reply') hint('Tap it to use it. Swipe up for another'); if (k === 'wheel') hint('Turn the wheel and pick a mode'); if (k === 'writing') hint('Reading the chat');
    if (k === 'button' && !phone.typed) hint(done ? 'Tap the W to start over' : 'Go on, tap the W');
  };
  phone.on.used = () => { e.send.tabIndex = 0; hint('Now you press send'); };
  phone.on.sent = () => { e.send.tabIndex = -1; done = true; hint('Sent by you, not by Wingman'); phone.after(1.3, () => { phone.say('you', 'perfect, see you there'); hint('Tap the W to start over'); }); };

  // The W: tap for a reply, hold for the modes, slide while holding to turn the wheel.
  let hold, held = false, downY = 0, base = 0;
  e.w.addEventListener('pointerdown', ev => { downY = ev.clientY; held = false; e.w.setPointerCapture(ev.pointerId); act(() => phone.press()); clearTimeout(hold); hold = setTimeout(() => { if (done) return; held = true; base = phone.mode; act(() => phone.open()); }, 420); });
  e.w.addEventListener('pointermove', ev => { if (held) act(() => { phone.dragTurn = base - (ev.clientY - downY) / 40 * 1.7; }); });
  const letGo = ev => { clearTimeout(hold); if (held && Math.abs(ev.clientY - downY) > 13) settle(Math.round(phone.dragTurn)); };
  e.w.addEventListener('pointerup', letGo); e.w.addEventListener('pointercancel', () => clearTimeout(hold));
  e.w.addEventListener('contextmenu', ev => ev.preventDefault());
  e.w.addEventListener('click', () => { if (held) { held = false; return; } act(() => { if (done) { start(); phone.go('button', { w: 56, h: 56 }); return; } if (phone.kind === 'button') { phone.type(''); phone.write(); } else if (phone.kind === 'reply') phone.open(); }); });
  const settle = to => act(() => { phone.spin(to); phone.after(.32, () => phone.pick(to)); });

  // The reply: tap to use it, up or down for another.
  let from = null, slid = false;
  e.reply.addEventListener('pointerdown', ev => { from = ev.clientY; slid = false; e.reply.setPointerCapture(ev.pointerId); });
  e.reply.addEventListener('pointermove', ev => { if (from != null && Math.abs(ev.clientY - from) > 22) { const d = ev.clientY < from ? 1 : -1; from = null; slid = true; act(() => phone.step(d)); } });
  e.reply.addEventListener('click', () => { if (slid) { slid = false; return; } act(() => phone.use()); });
  e.reply.addEventListener('keydown', ev => { const d = { ArrowUp: 1, ArrowDown: -1 }[ev.key]; if (d) { ev.preventDefault(); act(() => phone.step(d)); } });
  e.send.addEventListener('click', () => act(() => phone.send()));

  // The wheel
  let wheel = null;
  e.wheel.addEventListener('pointerdown', ev => { wheel = { y: ev.clientY, at: phone.turn(), slid: false }; e.wheel.setPointerCapture(ev.pointerId); });
  e.wheel.addEventListener('pointermove', ev => { if (!wheel) return; const dy = ev.clientY - wheel.y; if (Math.abs(dy) > 6) wheel.slid = true; if (wheel.slid) act(() => { phone.dragTurn = wheel.at - dy / 40 * 1.7; }); });
  e.wheel.addEventListener('pointerup', ev => { if (!wheel) return; const r = e.wheel.getBoundingClientRect(), row = r.height / 144 * 40, to = wheel.slid ? phone.dragTurn : wheel.at + (ev.clientY - r.top - r.height / 2) / row; wheel = null; settle(Math.round(to)); });
  phone.root.addEventListener('keydown', ev => {
    if (phone.kind === 'wheel') { const d = { ArrowUp: -1, ArrowDown: 1 }[ev.key]; if (d) { ev.preventDefault(); act(() => phone.spin(phone.turnTo + d)); } if (ev.key === 'Enter' && ev.target === e.w) { ev.preventDefault(); act(() => phone.pick()); } }
    if (ev.key === 'Escape' && phone.kind !== 'button') act(() => phone.close());
  });
  e.tools.addEventListener('click', ev => { const what = ev.target.closest('button')?.dataset.do; if (what === 'close') act(() => phone.close()); if (what === 'others') act(() => phone.write()); });

  /* Draws only while something moves and the chat is in sight. */
  let running = false, until = 0;
  const frame = () => { const t = now(); phone.tick(t); if (visible && (t < until || phone.queue.length || phone.kind === 'writing')) requestAnimationFrame(frame); else running = false; };
  function wake(s = 2.6) { until = Math.max(until, now() + s); if (!running) { running = true; requestAnimationFrame(frame); } }
  new IntersectionObserver(([x]) => { visible = x.isIntersecting; if (visible) wake(); }).observe(phone.root);
  document.fonts.ready.then(() => { phone.now = now(); start(); wake(); });
  // Until someone touches it, the W gives a small nudge now and then.
  let nudges = 0;
  if (!still) { const nudge = setInterval(() => { if (touched || nudges > 5) return clearInterval(nudge); if (visible && !document.hidden) { nudges++; phone.tick(now()); phone.press(); wake(.7); } }, 4000); }

  /* Two more phones, that only show a page of the app. They are made when you get close. */
  const shown = (box, beside) => { const el = $(box + ' .phone'); el.style.setProperty('--scale', Math.min(.9, beside / 384).toFixed(3)); const p = new Phone(el), pages = wingmanPanes(p); el.inert = true; p.tick(0); return { el, pages }; };
  near($('#know'), () => {
    const { el, pages } = shown('#know', $('.notes').clientWidth); pages.memory(true, still ? 9 : 0); if (still) return;
    near(el, () => { const t0 = now(), run = () => { const t = now() - t0; pages.memory(true, t); if (t < 3) requestAnimationFrame(run); }; run(); }, '-30% 0px');
  });

  /* Nine styles: the panel and the phone in it take the colour, as in the app. */
  const answer = $('#answer'), list = $('#list'), panel = $('.styles'), flood = $('.flood'); let style = null, chosen = 3, at = 3, sliding = false;
  const slide = () => { at += (chosen - at) * .2; if (Math.abs(chosen - at) < .004) at = chosen; style.style(true, at); if (at !== chosen) requestAnimationFrame(slide); else sliding = false; };
  const choose = (i, ev) => {
    const tone = WingmanTones[i], first = !ev, r = panel.getBoundingClientRect(); if (ev && i === chosen) return;
    if (ev) { const b = ev.currentTarget.getBoundingClientRect(); flood.style.setProperty('--x', b.left + b.width / 2 - r.left + 'px'); flood.style.setProperty('--y', b.top + b.height / 2 - r.top + 'px'); panel.style.setProperty('--was', WingmanTones[chosen].color); }
    chosen = i; panel.style.setProperty('--now', tone.color); panel.style.setProperty('--on', tone.ink); [...list.children].forEach((b, k) => b.setAttribute('aria-pressed', k === i)); answer.textContent = tone.reply; if (first) return;
    for (const [el, name] of [[flood, 'go'], [answer, 'in']]) { el.classList.remove(name); void el.offsetWidth; el.classList.add(name); }
    if (style) { if (still) { at = chosen; style.style(true, at); } else if (!sliding) { sliding = true; slide(); } }
  };
  WingmanTones.forEach((m, i) => { const b = document.createElement('button'); b.type = 'button'; b.textContent = m.name; b.addEventListener('click', ev => choose(i, ev)); list.append(b); });
  choose(3); if (innerWidth > 900) near($('#look'), () => { style = shown('#look', $('#look').clientWidth || 384).pages; at = chosen; style.style(true, at); });

  /* The video: upright on phones, wide elsewhere */
  const reel = $('#reel'), shape = matchMedia('(max-width: 600px)').matches ? 'tall' : 'wide';
  near(reel, () => { reel.poster = `assets/poster-${shape}.webp`; }); reel.src = `assets/video-${shape}.mp4`;
  $('#play').addEventListener('click', () => reel.play());
  reel.addEventListener('play', () => { reel.controls = true; reel.parentNode.classList.add('playing'); });
  reel.addEventListener('ended', () => { reel.controls = false; reel.parentNode.classList.remove('playing'); reel.load(); });
})();
