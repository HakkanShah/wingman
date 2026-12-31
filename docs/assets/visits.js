/* Counts a visit to this website: how far it went, whether the video was watched, a click on Download. The app itself has nothing like this.
   Off for browsers that ask not to be tracked, and for anyone who pressed "Don't count my visits". */
(() => {
  const RELAY = document.currentScript.dataset.to, KEY = 'wingman-visits', $ = s => document.querySelector(s), store = { get() { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch { return {}; } }, set(v) { try { localStorage.setItem(KEY, JSON.stringify(v)); } catch {} } };
  const asked = navigator.globalPrivacyControl || navigator.doNotTrack === '1', was = store.get(), button = $('#count'); let off = asked || was.off;
  const label = () => { button.textContent = asked ? 'Your visits are not counted' : off ? 'Count my visits' : "Don't count my visits"; button.disabled = !!asked; };
  if (button) { label(); button.addEventListener('click', () => { off = !off; store.set(off ? { off: true } : {}); label(); }); }
  if (off || !RELAY) return;

  const day = Math.floor(Date.now() / 864e5), v = { visits: (was.visits || 0) + 1, days: was.day ? day - was.day : 0, from: document.referrer && new URL(document.referrer).host !== location.host ? new URL(document.referrer).host : (new URLSearchParams(location.search).get('utm_source') || ''), screen: `${screen.width}x${screen.height}`, language: navigator.language, zone: Intl.DateTimeFormat().resolvedOptions().timeZone, seconds: 0, scroll: 0, video: null, parts: ['top'], styles: [], links: [], pokes: 0, tried: false, download: '' };
  store.set({ visits: v.visits, day });

  let card = null, sending = null, sent = 0, timer = 0, since = performance.now(), before = 0;
  const seconds = () => Math.round((before + (document.hidden ? 0 : performance.now() - since)) / 1000);
  const send = (now, gone) => {
    if (off) return; clearTimeout(timer); timer = 0; sent = performance.now(); v.seconds = seconds();
    const go = () => fetch(RELAY, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ ...v, card, now, gone }), keepalive: true, credentials: 'omit' }).then(r => r.status === 200 ? r.json() : null).then(r => { if (r?.card) card = r.card; }).catch(() => {});
    // The first answer brings the card; until it is there the next report waits, so that a visit stays one card. A download can't wait: the page is about to go.
    if (!card && sending && now !== 'download') { const first = sending; first.then(go); } else sending = go();
  };
  /** Soon, but not more often than every 15 seconds. */
  const soon = () => { if (!timer) timer = setTimeout(send, Math.max(1500, 15000 - (performance.now() - sent))); };

  const depth = () => { const p = Math.round((scrollY + innerHeight) / document.documentElement.scrollHeight * 100), q = Math.min(100, p >= 98 ? 100 : p); if (q > v.scroll) { if (Math.floor(q / 25) > Math.floor(v.scroll / 25)) soon(); v.scroll = q; } };
  addEventListener('scroll', depth, { passive: true });
  const look = new IntersectionObserver(all => all.forEach(x => { if (x.isIntersecting) { const n = x.target.dataset.part; if (!v.parts.includes(n)) { v.parts.push(n); soon(); } } }), { rootMargin: '-45% 0px -45% 0px' });
  for (const [part, s] of [['video', '#video'], ['try', '#try'], ['styles', '#styles'], ['learns', '.real'], ['privacy', '#privacy'], ['install', '#install'], ['end', '.last']]) { const el = $(s); if (el) { el.dataset.part = part; look.observe(el); } }

  const reel = $('#reel'); reel?.addEventListener('play', () => { v.video ??= 0; soon(); });
  reel?.addEventListener('timeupdate', () => { if (!reel.duration) return; const p = Math.round(reel.currentTime / reel.duration * 100); if (p > (v.video ?? -1)) { const step = Math.floor(p / 25) > Math.floor((v.video || 0) / 25); v.video = p; if (step) soon(); } }); reel?.addEventListener('ended', () => { v.video = 100; soon(); });
  $('#alive')?.addEventListener('click', () => { v.pokes++; soon(); }); $('#demo')?.addEventListener('pointerdown', () => { if (!v.tried) { v.tried = true; soon(); } });
  $('#list')?.addEventListener('click', e => { const b = e.target.closest('button'); if (b && !v.styles.includes(b.textContent)) { v.styles.push(b.textContent); soon(); } });
  document.addEventListener('click', e => { const a = e.target.closest('a'); if (!a) return; if (a.hasAttribute('data-download')) { v.download = a.closest('[data-part]')?.dataset.part || (a.closest('.hero') ? 'top' : 'menu'); send('download'); } else if (a.host !== location.host) { v.links.push(a.textContent.trim().slice(0, 24)); soon(); } });
  document.addEventListener('visibilitychange', () => { if (document.hidden) { before += performance.now() - since; send('', true); } else { since = performance.now(); soon(); } });
  const start = () => { depth(); send(); }; if (document.readyState === 'complete') start(); else addEventListener('load', start);
})();
