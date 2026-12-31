// Takes what visits.js on the website reports and shows it in Discord: one card for each visit, which is
// updated as the visit goes on, and one more message for a click on Download.
// DISCORD_WEBHOOK is set where this runs. It never goes into the repository or to the browser.
const { createHmac, timingSafeEqual } = require('crypto');
const SITE = 'https://hakkanshah.github.io', HOOK = () => process.env.DISCORD_WEBHOOK || '';
const SECTIONS = { top: 'Top', video: 'Video', try: 'Try it', styles: 'Styles', learns: 'It learns', privacy: 'Privacy', install: 'Install', end: 'End' };

const text = (v, max) => String(v ?? '').replace(/[^\p{L}\p{N} .,:/?&=+_-]/gu, '').replace(/https?:\/\//g, '').trim().slice(0, max);
const whole = (v, max) => Math.min(max, Math.max(0, Math.round(Number(v) || 0)));
const time = s => s < 60 ? `${s} s` : `${Math.floor(s / 60)} min ${s % 60} s`;
const sign = id => createHmac('sha256', HOOK()).update(id).digest('hex').slice(0, 24);
const signed = card => { const [id, mark] = String(card || '').split('.'); if (!/^\d{5,25}$/.test(id) || mark?.length !== 24) return null; return timingSafeEqual(Buffer.from(mark), Buffer.from(sign(id))) ? id : null; };

// A brake for each address and one for all, for as long as this copy of the server lives.
const seen = new Map();
const often = (who, most) => { const t = Date.now(), last = (seen.get(who) || []).filter(x => t - x < 600000); last.push(t); seen.set(who, last); if (seen.size > 2000) seen.delete(seen.keys().next().value); return last.length > most; };

const device = ua => [/iPad|Tablet/.test(ua) ? 'Tablet' : /Mobi|Android|iPhone/.test(ua) ? 'Phone' : 'Computer', /Android ([\d.]+)/.test(ua) ? 'Android ' + ua.match(/Android ([\d.]+)/)[1] : /iPhone|iPad/.test(ua) ? 'iOS' : /Windows/.test(ua) ? 'Windows' : /Mac OS/.test(ua) ? 'macOS' : /Linux/.test(ua) ? 'Linux' : 'unknown', /Instagram/.test(ua) ? 'Instagram' : /FBAN|FBAV/.test(ua) ? 'Facebook' : /EdgA?\//.test(ua) ? 'Edge' : /OPR\//.test(ua) ? 'Opera' : /SamsungBrowser/.test(ua) ? 'Samsung Internet' : /Firefox|FxiOS/.test(ua) ? 'Firefox' : /Chrome|CriOS/.test(ua) ? 'Chrome' : /Safari/.test(ua) ? 'Safari' : 'unknown'].join(', ');
const place = h => { const get = n => { try { return text(decodeURIComponent(h['x-vercel-ip-' + n] || ''), 60); } catch { return ''; } }; let country = get('country'); try { country = new Intl.DisplayNames(['en'], { type: 'region' }).of(country); } catch {} return [get('city'), get('country-region'), country].filter(Boolean).join(', ') || 'unknown'; };

function card(v, h) {
  const back = whole(v.visits, 9999), scroll = whole(v.scroll, 100), video = v.video == null ? null : whole(v.video, 100), did = [];
  if (whole(v.pokes, 999)) did.push(`Poked the W ${whole(v.pokes, 999)}×`); if (v.tried) did.push('Tried the demo chat');
  const styles = (Array.isArray(v.styles) ? v.styles : []).slice(0, 9).map(s => text(s, 14)).filter(Boolean); if (styles.length) did.push('Styles: ' + styles.join(', '));
  const links = (Array.isArray(v.links) ? v.links : []).slice(0, 6).map(s => text(s, 24)).filter(Boolean); if (links.length) did.push('Opened: ' + links.join(', '));
  const parts = (Array.isArray(v.parts) ? v.parts : []).filter(p => Object.hasOwn(SECTIONS, p)).slice(0, 8).map(p => SECTIONS[p]), field = (name, value, inline = true) => ({ name, value: String(value || '-').slice(0, 1000), inline });
  return {
    title: (v.download ? '⬇️ Downloaded' : back > 1 ? '🔁 Came back' : '👋 New visitor') + (v.gone ? '' : ' · here now'), color: v.download ? 0x3cc08a : back > 1 ? 0xffc52e : 0xff3b1f, timestamp: new Date().toISOString(),
    fields: [
      field('From', place(h)), field('Device', device(h['user-agent'] || '')), field('Visit', back > 1 ? `Number ${back}, last ${whole(v.days, 9999) ? whole(v.days, 9999) + ' days ago' : 'today'}` : 'First'),
      field('Came from', text(v.from, 90) || 'Direct'), field('Time on page', time(whole(v.seconds, 86400))), field('Scrolled', `${scroll}%`),
      field('Video', video === null ? 'Not played' : video >= 97 ? 'Watched to the end' : `Watched ${video}%`), field('Download', v.download ? `Clicked (${Object.hasOwn(SECTIONS, v.download) ? SECTIONS[v.download] : 'Menu'})` : 'No'), field('Screen', text(v.screen, 14)),
      field('Saw', parts.join(' → '), false), ...(did.length ? [field('Did', did.join('\n'), false)] : []),
    ],
    footer: { text: [text(v.language, 12), text(v.zone, 40)].filter(Boolean).join(' · ') || 'Wingman website' },
  };
}

module.exports = async (req, res) => {
  const h = req.headers; res.setHeader('Access-Control-Allow-Origin', SITE); res.setHeader('Vary', 'Origin'); res.setHeader('Cache-Control', 'no-store');
  if (req.method === 'OPTIONS') { res.setHeader('Access-Control-Allow-Methods', 'POST'); res.setHeader('Access-Control-Allow-Headers', 'content-type'); return res.status(204).end(); }
  if (req.method !== 'POST' || h.origin !== SITE) return res.status(403).end();
  if (!HOOK() || /bot|crawl|spider|preview|lighthouse|headless/i.test(h['user-agent'] || '') || Number(h['content-length'] || 0) > 3000) return res.status(204).end();
  if (often(h['x-real-ip'] || '?', 40) || often('all', 600)) return res.status(429).end();
  let v; try { v = typeof req.body === 'object' && req.body ? req.body : JSON.parse(req.body); } catch { return res.status(400).end(); } if (!v || typeof v !== 'object') return res.status(400).end();

  const embed = card(v, h), send = (way, method, body) => fetch(HOOK() + way, { method, headers: { 'content-type': 'application/json' }, body: JSON.stringify({ allowed_mentions: { parse: [] }, ...body }), signal: AbortSignal.timeout(6000) });
  try {
    // A click on Download gets a message of its own, because Discord does not notify about a changed one.
    if (v.now === 'download') await send('', 'POST', { username: 'Wingman website', content: `⬇️ **Download clicked** · ${place(h)} · ${device(h['user-agent'] || '')}` });
    const old = signed(v.card);
    if (old) { const r = await send('/messages/' + old, 'PATCH', { embeds: [embed] }); return res.status(r.ok ? 204 : 502).end(); }
    const r = await send('?wait=true', 'POST', { username: 'Wingman website', embeds: [embed] }); if (!r.ok) return res.status(502).end();
    const { id } = await r.json(); return res.status(200).json({ card: `${id}.${sign(id)}` });
  } catch { return res.status(502).end(); }
};
