// Takes what visits.js on the website reports and shows it in Discord: one card for each visit, which is
// updated as the visit goes on, and one more message for a click on Download.
// DISCORD_WEBHOOK is set where this runs. It never goes into the repository or to the browser.
const { createHmac, timingSafeEqual } = require('crypto');
const SITE = 'https://hakkanshah.github.io', HOOK = () => process.env.DISCORD_WEBHOOK || '';
const SECTIONS = { top: 'Top', video: 'Video', try: 'Try it', styles: 'Styles', learns: 'It learns', privacy: 'Privacy', install: 'Install', end: 'End' };

const text = (v, max) => String(v ?? '').replace(/[^\p{L}\p{N} .,:/?&=+_-]/gu, '').replace(/\/{2,}/g, '').trim().slice(0, max);
const whole = (v, max) => Math.min(max, Math.max(0, Math.round(Number(v) || 0)));
const time = s => s < 60 ? `${s} s` : `${Math.floor(s / 60)} min ${s % 60} s`;
const sign = id => createHmac('sha256', HOOK()).update(id).digest('hex').slice(0, 24);
const signed = card => { const [id, mark] = String(card || '').split('.'); if (!/^\d{5,25}$/.test(id) || mark?.length !== 24) return null; return timingSafeEqual(Buffer.from(mark), Buffer.from(sign(id))) ? id : null; };

// A brake for each address and one for all, for as long as this copy of the server lives.
const seen = new Map();
const often = (who, most) => { const t = Date.now(), last = (seen.get(who) || []).filter(x => t - x < 600000); last.push(t); seen.set(who, last); if (seen.size > 2000) seen.delete(seen.keys().next().value); return last.length > most; };

// Reports can overtake each other. An older one must not undo a newer one.
const newest = new Map(), late = (id, at) => { if (at < (newest.get(id) || 0)) return true; newest.set(id, at); if (newest.size > 2000) newest.delete(newest.keys().next().value); return false; };

const device = ua => [/iPad|Tablet/.test(ua) ? 'Tablet' : /Mobi|Android|iPhone/.test(ua) ? 'Phone' : 'Computer', /Android ([\d.]+)/.test(ua) ? 'Android ' + ua.match(/Android ([\d.]+)/)[1] : /iPhone|iPad/.test(ua) ? 'iOS' : /Windows/.test(ua) ? 'Windows' : /Mac OS/.test(ua) ? 'macOS' : /Linux/.test(ua) ? 'Linux' : 'unknown', /Instagram/.test(ua) ? 'Instagram' : /FBAN|FBAV/.test(ua) ? 'Facebook' : /EdgA?\//.test(ua) ? 'Edge' : /OPR\//.test(ua) ? 'Opera' : /SamsungBrowser/.test(ua) ? 'Samsung Internet' : /Firefox|FxiOS/.test(ua) ? 'Firefox' : /Chrome|CriOS/.test(ua) ? 'Chrome' : /Safari/.test(ua) ? 'Safari' : 'unknown'].join(', ');
const place = h => { const get = n => { try { return text(decodeURIComponent(h['x-vercel-ip-' + n] || ''), 60); } catch { return ''; } }; let country = get('country'); try { country = new Intl.DisplayNames(['en'], { type: 'region' }).of(country); } catch {} return [get('city'), get('country-region'), country].filter(Boolean).join(', ') || 'unknown'; };

// Few lines, so that a card is read at a glance on a phone.
function card(v, h) {
  const back = whole(v.visits, 9999), days = whole(v.days, 9999), video = v.video == null ? null : whole(v.video, 100), pokes = whole(v.pokes, 999), played = whole(v.played, 86400);
  const list = (given, most, max) => (Array.isArray(given) ? given : []).slice(0, most).map(x => text(x, max)).filter(Boolean).join(', '), row = (...parts) => parts.filter(Boolean).join(' · ');
  const styles = list(v.styles, 9, 14), links = list(v.links, 6, 24), saw = (Array.isArray(v.parts) ? v.parts : []).filter(p => Object.hasOwn(SECTIONS, p)).slice(0, 8).map(p => SECTIONS[p]).join(' → ');
  const did = row(pokes && v.puppy !== true && `poked the W ${pokes}×`, v.tried && 'tried the demo', styles && 'styles: ' + styles, links && 'opened: ' + links);
  return {
    title: v.download ? '⬇️ Downloaded' : back > 1 ? '🔁 Came back' : '👋 New visitor', color: v.download ? 0x3cc08a : back > 1 ? 0xffc52e : 0xff3b1f, timestamp: new Date().toISOString(),
    description: [
      '📍 ' + row(place(h), device(h['user-agent'] || '')),
      '🔗 ' + row(text(v.from, 90) || 'Direct', back > 1 ? `visit ${back}, last ${days > 1 ? days + ' days ago' : days ? 'yesterday' : 'today'}` : 'first visit'),
      // Discord keeps "3 minutes ago" right by itself, so a card stays true even if the last report never came.
      `⏱️ **Stayed ${time(whole(v.seconds, 86400))}** · ${v.gone ? 'left' : 'here, last seen'} <t:${Math.floor(Date.now() / 1000)}:R>`,
      '📜 ' + row(`scrolled ${whole(v.scroll, 100)}%`, video === null ? 'no video' : video >= 97 ? 'whole video' : `video ${video}%`),
      pokes && v.puppy === true && `🐶 Played with the puppy for ${time(Math.max(1, played))} · ${pokes} ${pokes > 1 ? 'touches' : 'touch'}`,
      saw && '👀 ' + saw, did && '👉 ' + did,
    ].filter(Boolean).join('\n').slice(0, 2000),
    footer: { text: row(text(v.screen, 14), text(v.language, 12), text(v.zone, 40)) || 'Wingman website' },
  };
}

module.exports = async (req, res) => {
  const h = req.headers; res.setHeader('Access-Control-Allow-Origin', SITE); res.setHeader('Vary', 'Origin'); res.setHeader('Cache-Control', 'no-store');
  if (req.method === 'OPTIONS') { res.setHeader('Access-Control-Allow-Methods', 'POST'); res.setHeader('Access-Control-Allow-Headers', 'content-type'); return res.status(204).end(); }
  if (req.method !== 'POST' || h.origin !== SITE) return res.status(403).end();
  if (!HOOK() || /bot|crawl|spider|preview|lighthouse|headless/i.test(h['user-agent'] || '') || Number(h['content-length'] || 0) > 3000) return res.status(204).end();
  if (often(h['x-real-ip'] || '?', 90) || often('all', 1500)) return res.status(429).end();
  let v; try { v = typeof req.body === 'object' && req.body ? req.body : JSON.parse(req.body); } catch { return res.status(400).end(); } if (!v || typeof v !== 'object') return res.status(400).end();

  const embed = card(v, h), once = (way, method, body) => fetch(HOOK() + way, { method, headers: { 'content-type': 'application/json' }, body: JSON.stringify({ allowed_mentions: { parse: [] }, ...body }), signal: AbortSignal.timeout(6000) });
  // The last report of a visit comes only once, so a try that fails is made again here: after the wait that Discord asks for when many
  // are here at once, or at once when the connection was dropped while this server slept. The log tells of tries, never of visitors.
  const send = async (...all) => {
    for (let more = 2; ; more--) {
      let r = null, why = ''; try { r = await once(...all); why = r.status; } catch (e) { why = e.cause?.code || e.name; }
      console.log(all[1], v.gone ? 'left' : 'here', why); const wait = r?.status === 429 ? Number(r.headers.get('retry-after')) || 1 : .3;
      if (r && r.status !== 429 && r.status < 500) return r;
      if (!more || wait > 4 || (all[1] === 'POST' && why === 'TimeoutError')) return r || { ok: false }; // it may have arrived, and one card is enough
      await new Promise(q => setTimeout(q, wait * 1000 + 50));
    }
  };
  try {
    // A click on Download gets a message of its own, because Discord does not notify about a changed one.
    if (v.now === 'download') await send('', 'POST', { username: 'Wingman website', content: `⬇️ **Download clicked** · ${place(h)} · ${device(h['user-agent'] || '')}` });
    if (v.alone === true) return res.status(204).end(); // the card of this visit is still on its way
    const old = signed(v.card);
    if (old) { if (late(old, whole(v.at, 1e14))) return res.status(204).end(); const r = await send('/messages/' + old, 'PATCH', { embeds: [embed] }); return res.status(r.ok ? 204 : 502).end(); }
    const r = await send('?wait=true', 'POST', { username: 'Wingman website', embeds: [embed] }); if (!r.ok) return res.status(502).end();
    const { id } = await r.json(); return res.status(200).json({ card: `${id}.${sign(id)}` });
  } catch { return res.status(502).end(); }
};
