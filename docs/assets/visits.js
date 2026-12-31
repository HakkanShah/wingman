/* Counts a visit to this website: how far it went, whether the video was watched, how long the puppy was played with, a click on Download. The app itself has nothing like this.
   Off for browsers that ask not to be tracked, and for anyone who pressed "Don't count my visits". */
(() => {
  const RELAY = document.currentScript.dataset.to, KEY = 'wingman-visits', $ = s => document.querySelector(s), store = { get() { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch { return {}; } }, set(v) { try { localStorage.setItem(KEY, JSON.stringify(v)); } catch {} } };
  const asked = navigator.globalPrivacyControl || navigator.doNotTrack === '1', was = store.get(), button = $('#count'); let off = asked || was.off;
  const label = () => { button.textContent = asked ? 'Your visits are not counted' : off ? 'Count my visits' : "Don't count my visits"; button.disabled = !!asked; };
  if (button) { label(); button.addEventListener('click', () => { off = !off; store.set(off ? { off: true } : {}); label(); }); }
  if (off || !RELAY) return;

  // A reload, or a page left and opened again in the same tab within half an hour, is still the same visit.
  const NOTE = KEY + '-now', AGAIN = 18e5, kept = (() => { try { const k = JSON.parse(sessionStorage.getItem(NOTE)); return k && Date.now() - k.at < AGAIN ? k : null; } catch { return null; } })();
  const day = Math.floor(Date.now() / 864e5), v = kept?.v || { visits: (was.visits || 0) + 1, days: was.day ? day - was.day : 0, from: document.referrer && new URL(document.referrer).host !== location.host ? new URL(document.referrer).host : (new URLSearchParams(location.search).get('utm_source') || ''), screen: `${screen.width}x${screen.height}`, language: navigator.language, zone: Intl.DateTimeFormat().resolvedOptions().timeZone, seconds: 0, scroll: 0, video: null, parts: ['top'], styles: [], links: [], pokes: 0, puppy: false, played: 0, tried: false, download: '' };
  if (!kept) store.set({ visits: v.visits, day });
  const reel = $('#reel'); let card = kept?.card || null, busy = false, again = false, sent = -Infinity, timer = 0;

  // Time spent here: while the page is in front and somebody is there. After two minutes without a move it stops, unless the video runs.
  const IDLE = 12e4; let spent = v.seconds * 1000, mark = document.hidden ? performance.now() : 0, active = performance.now();
  const there = () => performance.now() - active < IDLE || (reel && !reel.paused && !reel.ended);
  const count = () => { const t = performance.now(); if (!document.hidden && there()) spent += Math.min(t - mark, 5000); mark = t; }; // a computer that slept does not count
  for (const what of ['pointermove', 'pointerdown', 'scroll', 'keydown', 'touchmove']) addEventListener(what, () => { active = performance.now(); }, { passive: true });

  /** As plain text, for which the browser asks no permission first. That question got lost when the page was closing, and the time with it. */
  const report = more => { count(); v.seconds = Math.round(spent / 1000); v.played = played(); sent = performance.now(); const body = JSON.stringify({ ...v, card, at: Date.now(), ...more }); try { sessionStorage.setItem(NOTE, JSON.stringify({ at: Date.now(), v, card })); } catch {} return body; };
  const post = body => fetch(RELAY, { method: 'POST', body, keepalive: true, credentials: 'omit' });
  // One report at a time, and the next waits for the card that the first one brings, so that a visit stays one card.
  const send = async () => {
    clearTimeout(timer); timer = 0; if (off) return; if (busy) { again = true; return; } busy = true; again = false;
    try { const r = await post(report({ gone: document.hidden })); if (r.status === 200) { card = (await r.json()).card || card; report(); } else if (!r.ok) again = true; } catch { again = true; }
    busy = false; if (again && !document.hidden) soon();
  };
  /** The page may be closing: this goes out at once, and nobody waits for an answer. */
  let left = -Infinity; const leave = () => { if (off || performance.now() - left < 500) return; if (!card) { again = true; return; } left = performance.now(); const body = report({ gone: true }); if (!navigator.sendBeacon?.(RELAY, body)) post(body).catch(() => {}); };
  /** Soon, but not more often than every 15 seconds. */
  const soon = () => { if (!timer) timer = setTimeout(send, Math.max(1500, 15000 - (performance.now() - sent))); };
  setInterval(() => { count(); if (!document.hidden && there() && performance.now() - sent > 20000) soon(); }, 1000);

  const depth = () => { const p = Math.round((scrollY + innerHeight) / document.documentElement.scrollHeight * 100), q = Math.min(100, p >= 98 ? 100 : p); if (q > v.scroll) { if (Math.floor(q / 25) > Math.floor(v.scroll / 25)) soon(); v.scroll = q; } };
  addEventListener('scroll', depth, { passive: true });
  const look = new IntersectionObserver(all => all.forEach(x => { if (x.isIntersecting) { const n = x.target.dataset.part; if (!v.parts.includes(n)) { v.parts.push(n); soon(); } } }), { rootMargin: '-45% 0px -45% 0px' });
  for (const [part, s] of [['video', '#video'], ['try', '#try'], ['styles', '#styles'], ['learns', '.real'], ['privacy', '#privacy'], ['install', '#install'], ['end', '.last']]) { const el = $(s); if (el) { el.dataset.part = part; look.observe(el); } }

  reel?.addEventListener('play', () => { v.video ??= 0; soon(); });
  reel?.addEventListener('timeupdate', () => { if (!reel.duration) return; const p = Math.round(reel.currentTime / reel.duration * 100); if (p > (v.video ?? -1)) { const step = Math.floor(p / 25) > Math.floor((v.video || 0) / 25); v.video = p; if (step) soon(); } }); reel?.addEventListener('ended', () => { v.video = 100; soon(); });
  // Time with the puppy: every touch and the few seconds after it, so that a page left open does not count as playing.
  const alive = $('#alive'), AFTER = 6000; let play = v.played * 1000, last = -Infinity, down = 0, rest = 0;
  const played = () => Math.round((play + (last > 0 ? Math.min(performance.now() - last, AFTER) : 0)) / 1000);
  const touch = from => { play += (last > 0 ? Math.min(Math.max(0, from - last), AFTER) : 0) + performance.now() - from; last = performance.now(); if (!v.pokes++) soon(); clearTimeout(rest); rest = setTimeout(soon, AFTER); };
  alive?.addEventListener('pointerdown', () => { down = performance.now(); }); alive?.addEventListener('pointerup', () => { if (down) touch(down); down = 0; }); alive?.addEventListener('pointercancel', () => { down = 0; }); // the page was scrolled
  alive?.addEventListener('click', e => { if (!e.detail) touch(performance.now()); }); addEventListener('wingman-puppy', () => { v.puppy = true; });
  $('#demo')?.addEventListener('pointerdown', () => { if (!v.tried) { v.tried = true; soon(); } });
  $('#list')?.addEventListener('click', e => { const b = e.target.closest('button'); if (b && !v.styles.includes(b.textContent)) { v.styles.push(b.textContent); soon(); } });
  document.addEventListener('click', e => { const a = e.target.closest('a'); if (!a) return; if (a.hasAttribute('data-download')) { v.download = a.closest('[data-part]')?.dataset.part || (a.closest('.hero') ? 'top' : 'menu'); post(report({ now: 'download', alone: !card })).then(r => r.status === 200 ? r.json() : null).then(() => soon()).catch(() => {}); } else if (a.host !== location.host) { v.links.push(a.textContent.trim().slice(0, 24)); soon(); } });
  // It counts from the moment somebody sees the page, not from when all of it has loaded, and not in a tab nobody opened.
  let begun = false; const start = () => { if (begun || document.hidden) return; begun = true; mark = Math.max(mark, performance.now() - 3000); depth(); send(); };
  document.addEventListener('visibilitychange', () => { if (document.hidden) { if (begun) { const t = performance.now(); if (there()) spent += Math.min(t - mark, 5000); mark = t; leave(); } } else { mark = active = performance.now(); if (begun) { if (again) send(); else soon(); } else start(); } });
  addEventListener('pagehide', () => { if (begun && !document.hidden) leave(); }); start();
})();
