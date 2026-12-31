(() => {
  const $ = s => document.querySelector(s), still = matchMedia('(prefers-reduced-motion: reduce)').matches;
  /** Runs once, a little before the element comes into sight. */
  const near = (el, fn, rootMargin = '600px 0px') => new IntersectionObserver((x, o) => { if (x.some(y => y.isIntersecting)) { o.disconnect(); fn(); } }, { rootMargin }).observe(el);

  /* The download buttons lead to the newest release. When GitHub answers, they start the download itself. */
  const newest = () => fetch('https://api.github.com/repos/HakkanShah/wingman/releases/latest').then(r => r.ok ? r.json() : Promise.reject()).then(r => {
    const apk = r.assets.find(a => a.name.endsWith('.apk')); if (!apk || !apk.browser_download_url.startsWith('https://github.com/HakkanShah/wingman/')) return;
    document.querySelectorAll('[data-download]').forEach(a => { a.href = apk.browser_download_url; });
    document.querySelectorAll('[data-version]').forEach(p => { p.textContent = `Version ${r.tag_name.replace(/^v/, '')}, ${(apk.size / 1e6).toFixed(1)} MB`; });
  }).catch(() => {});
  if (document.readyState === 'complete') newest(); else addEventListener('load', newest);

  /* Dark or light. The choice stays in this browser. */
  const root = document.documentElement, light = () => root.dataset.theme === 'light', label = () => { $('#theme').setAttribute('aria-label', light() ? 'Switch to the dark look' : 'Switch to the light look'); $('meta[name=theme-color]').content = light() ? '#e8e8eb' : '#0b0b0c'; };
  let turning = null; label(); $('#theme').addEventListener('click', () => {
    const r = $('#theme').getBoundingClientRect(), x = r.left + r.width / 2, y = r.top + r.height / 2, far = Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y)), turn = () => { if (light()) delete root.dataset.theme; else root.dataset.theme = 'light'; label(); try { localStorage.setItem('wingman-theme', light() ? 'light' : 'dark'); } catch {} };
    if (!document.startViewTransition || still) return turn();
    // Light bursts out of the sun, and is drawn back into the moon. A glowing ring rides on its edge.
    for (const [k, v] of [['--x', x + 'px'], ['--y', y + 'px'], ['--far', far + 'px'], ['--k', far / 160]]) root.style.setProperty(k, v);
    root.dataset.turn = light() ? 'in' : 'out'; const ring = document.createElement('i'); ring.className = 'ring'; const mine = turning = {};
    const change = document.startViewTransition(() => { turn(); document.querySelectorAll('.ring').forEach(o => o.remove()); document.body.append(ring); }); dispatchEvent(new Event('wingman-theme'));
    change.ready.catch(() => {}); change.finished.finally(() => { ring.remove(); if (turning === mine) delete root.dataset.turn; });
  });

  /* The bar shows where you are. */
  const pill = $('.top nav i'), links = [...document.querySelectorAll('.top nav a')]; let here = null;
  const mark = () => { links.forEach(a => a === here ? a.setAttribute('aria-current', 'true') : a.removeAttribute('aria-current')); pill.style.opacity = here ? 1 : 0; if (here) { pill.style.width = here.offsetWidth + 'px'; pill.style.transform = `translateX(${here.offsetLeft}px)`; } };
  const spy = new IntersectionObserver(all => { all.forEach(x => { const a = links.find(a => a.hash === '#' + x.target.id) || null; if (x.isIntersecting) here = a; else if (a && a === here) here = null; }); mark(); }, { rootMargin: '-50% 0px -49% 0px' });
  document.querySelectorAll('main > section').forEach(x => spy.observe(x)); addEventListener('resize', mark); document.fonts.ready.then(mark);

  /* The chat you can try */
  /* Phones on the page: never wider than the column with some air beside them, and on small screens a little shorter, so that all of one is in sight below the bar. */
  const small = () => innerWidth <= 900, height = small() ? { demo: 620, know: 590 } : { demo: 780, know: 780 };
  const size = (el, name, beside) => {
    const h = height[name] || 780, unit = parseFloat(getComputedStyle(document.documentElement).fontSize) / 16, high = innerHeight - (small() ? 160 : (name === 'look' ? 205 : 125) * unit);
    el.style.setProperty('--scale', Math.min(.94 * unit, Math.max(small() ? .66 : .5, high / (h + 24)), beside / (small() ? 400 : 384)).toFixed(3));
  };
  const sizes = [], sized = (el, name, beside) => { const f = () => size(el, name, beside()); f(); sizes.push(f); };
  // The bar of a browser comes and goes while scrolling: only a new width counts then.
  let wide = innerWidth; addEventListener('resize', () => { if (small() && innerWidth === wide) return; wide = innerWidth; sizes.forEach(f => f()); });
  const now = () => performance.now() / 1000;
  sized($('#demo'), 'demo', () => $('#demo').parentNode.clientWidth - 2 * parseFloat(getComputedStyle($('#demo').parentNode).paddingLeft) || 320);
  near($('#demo'), () => {
  // Its own chat, another one than in the video.
  [['yes, 12th is on. which train are we taking?', 'in! packing this weekend', "coming, but I'll reach a day late. ok?"],
   ['yep, 12th', 'in', 'booked mine'],
   ['yes. my sunscreen has been ready since march', 'coming. I already told my boss I have a fever', "in, if I get the window and you don't sing"],
   ['no, I bought beach shorts for the office', 'goa? never heard of it. see you there', 'let me check with my very busy sofa'],
   ["yes, someone has to stop you doing karaoke", "coming. you still owe me for the last trip", "obviously. you'd get lost at the station"],
   ['yeah, all set for the 12th', "I'm in. send me the plan", 'yep, just need to pack'],
   ["Yes, I'm really looking forward to it", 'I am, thank you. Can I bring anything?', "Yes! Let me know what I owe for the stay"],
   ['Yes. Send me the train number', 'Coming. Book my ticket too', 'Yes, 12th to 15th. Then I have work'],
   ["Yes, the 12th is confirmed. I'll share my booking", 'Confirmed. Please send me the itinerary', 'I will be there. Shall I arrange the cab?'],
  ].forEach((r, i) => { WingmanModes[i].replies = r; });
  const phone = new Phone($('#demo'), { name: 'Kabir', height: height.demo, button: height.demo < 700 ? 392 : 470 }), e = phone.el, hint = t => { if ($('#hint').textContent !== t) $('#hint').textContent = t; };
  const QUESTION = 'you still coming to goa on the 12th?';
  let done = false, visible = true, touched = false;
  const act = fn => { phone.tick(now()); touched = true; fn(); wake(); };
  const start = () => { phone.clear(); done = false; phone.say('you', 'train tickets are almost gone'); phone.say('me', 'already?'); phone.after(touched ? .3 : .9, () => phone.say('you', QUESTION)); };
  phone.root.querySelector('[data-do=pen]').hidden = true; phone.root.querySelector('[data-do=pen]').style.display = 'none';
  const keys = [e.reply, e.send, ...e.tools.children];
  phone.on.kind = k => {
    e.reply.tabIndex = k === 'reply' ? 0 : -1; [...e.tools.children].forEach(b => { b.tabIndex = k === 'wheel' ? 0 : -1; });
    e.w.setAttribute('aria-label', k === 'button' ? 'Wingman, suggest a reply' : 'Change the mode');
    if (k === 'reply') hint('Tap it to use it. Swipe up for another'); if (k === 'wheel') hint('Turn the wheel and pick a mode'); if (k === 'writing') hint('Reading the chat');
    if (k === 'button' && !phone.typed) hint(done ? 'Tap the W to start over' : 'Go on, tap the W');
  };
  phone.on.used = () => { e.send.tabIndex = 0; hint('Now you press send'); };
  phone.on.sent = () => { e.send.tabIndex = -1; done = true; hint('Sent by you, not by Wingman'); phone.after(1.3, () => { phone.say('you', 'booked! pack light'); hint('Tap the W to start over'); }); };

  // The W: tap for a reply, hold for the modes, slide while holding to turn the wheel.
  let hold, held = false, downY = 0, base = 0, lifted = -9;
  e.w.addEventListener('pointerdown', ev => { downY = ev.clientY; held = false; e.w.setPointerCapture(ev.pointerId); act(() => phone.press()); clearTimeout(hold); hold = setTimeout(() => { if (done) return; held = true; base = phone.mode; act(() => phone.open()); }, 420); });
  e.w.addEventListener('pointermove', ev => { if (held) act(() => { phone.dragTurn = base - (ev.clientY - downY) / 40 * 1.7; }); });
  const letGo = ev => { clearTimeout(hold); if (held) lifted = now(); if (held && Math.abs(ev.clientY - downY) > 13) settle(Math.round(phone.dragTurn)); };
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
  // Lifting the finger that opened the wheel is no tap on the button that is now under it.
  e.tools.addEventListener('click', ev => { if (now() - lifted < .3) return; const what = ev.target.closest('button')?.dataset.do; if (what === 'close') act(() => phone.close()); if (what === 'others') act(() => phone.write()); });

  /* Draws only while something moves and the chat is in sight. */
  let running = false, until = 0;
  const frame = () => { const t = now(); phone.tick(t); if (visible && (t < until || phone.queue.length || phone.kind === 'writing')) requestAnimationFrame(frame); else running = false; };
  function wake(s = 2.6) { until = Math.max(until, now() + s); if (!running) { running = true; requestAnimationFrame(frame); } }
  new IntersectionObserver(([x]) => { visible = x.isIntersecting; if (visible) wake(); }).observe(phone.root);
  document.fonts.ready.then(() => { phone.now = now(); start(); wake(); });
  // Until someone touches it, the W gives a small nudge now and then.
  let nudges = 0;
  if (!still) { const nudge = setInterval(() => { if (touched || nudges > 5) return clearInterval(nudge); if (visible && !document.hidden) { nudges++; phone.tick(now()); phone.press(); wake(.7); } }, 4000); }

  });

  /* Two more phones, that only show a page of the app. They are made when you get close. */
  const KABIR = { name: 'Kabir', story: 'You two are planning Goa for the 12th. He finds the deals, you book.', facts: [['He gets seasick', 'Told by you'], ['You owe him for the train tickets', 'Plan or promise'], ['He likes the window seat', 'From your chat'], ['You two joke about his singing', 'From your chat']] };
  const shown = (box, beside) => { const el = $(box + ' .phone'); sized(el, box.slice(1), beside); const p = new Phone(el, { height: height[box.slice(1)] || 780 }), pages = wingmanPanes(p, 'assets/', KABIR); el.inert = true; p.tick(0); return { el, pages }; };
  near($('#know'), () => {
    const { el, pages } = shown('#know', () => $('.notes').clientWidth); pages.memory(true, still ? 9 : 0); if (still) return;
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
  choose(3); if (innerWidth > 900) near($('#look'), () => { style = shown('#look', () => $('.say').clientWidth).pages; at = chosen; style.style(true, at); });

  /* The video: upright on phones, wide elsewhere */
  const reel = $('#reel'), shape = matchMedia('(max-width: 600px)').matches ? 'tall' : 'wide';
  near(reel, () => { reel.poster = `assets/poster-${shape}.webp`; }); reel.src = `assets/video-${shape}.mp4`;
  $('#play').addEventListener('click', () => reel.play());
  reel.addEventListener('play', () => { reel.controls = true; reel.parentNode.classList.add('playing'); });
  reel.addEventListener('ended', () => { reel.controls = false; reel.parentNode.classList.remove('playing'); reel.load(); });
})();
