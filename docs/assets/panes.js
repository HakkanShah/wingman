/* Pages of the app, alive: Home, Style and what it remembers about someone. */
window.WingmanTones = [
  ['Like me', '#ff3b1f', 0, 'Your words, your spelling, your length', 'yeah for sure, 8 works. you get the snacks'], ['Short', '#ffc533', 0, 'A few words and done', 'yep, 8'], ['Funny', '#ff86bc', 0, 'Light, never forced', 'only if I can blame you when we lose'],
  ['Sarcastic', '#3cc08a', 0, 'Playful, never cruel', "no no, I'd much rather fold laundry"], ['Savage', '#7e0f22', 1, 'A roast between friends', 'coming. someone there has to know football'], ['Casual', '#67bdff', 0, 'Relaxed and friendly', "yeah I'm in, see you around 8"],
  ['Polite', '#2f49d8', 1, 'Warm and courteous', "I'd love to, thank you. Can I bring anything?"], ['Direct', '#c9eb4e', 0, 'Straight to the point', 'Coming. 8 pm. Save me a seat.'], ['Professional', '#0e5559', 1, 'Clear, without stiffness', "Yes, I'll be there at 8. See you then."],
].map(([name, color, pale, line, reply]) => ({ name, color, ink: pale ? '#f6f6f4' : '#0b0b0c', line, reply }));
/** [base] is where the pictures are. Gives back home(on, solid), style(on, tone) and memory(on, seconds since it opened). */
const RIYA = { name: 'Riya', story: 'You two are trying every new place in town. She picks, you book.', facts: [['She is vegetarian', 'Told by you'], ['You owe her for the movie tickets', 'Plan or promise'], ['She likes a window seat', 'From your chat'], ['You two joke about being late', 'From your chat']] };
window.wingmanPanes = (phone, base = 'assets/', who = RIYA) => {
  const TONES = WingmanTones, root = phone.el.panes, svg = d => `<svg viewBox="0 0 24 24"><path d="${d}"/></svg>`, CHAT = svg('M12 4c5 0 8.5 3.2 8.5 7.4S17 18.800 12 18.800c-1 0-2-.1-2.900-.4L4.500 20l1.100-3.600C4.300 15.100 3.500 13.400 3.500 11.400 3.500 7.200 7 4 12 4z'), PEN = svg('M5 19l1-4.2L16.5 4.3a1.5 1.5 0 0 1 2.1 0l1.100 1.1a1.5 1.5 0 0 1 0 2.1L9.200 18z'), DIALS = svg('M3 8h9M18 8h3M3 16h3M12 16h9M15 5.200a2.800 2.800 0 1 0 0 5.600 2.800 2.800 0 0 0 0-5.600zM9 13.200a2.800 2.800 0 1 0 0 5.600 2.800 2.800 0 0 0 0-5.600z');
  const bar = k => `<div class="bar">${[[CHAT, 'Chats'], [PEN, 'Style'], [DIALS, 'Settings']].map(([i, n], x) => x === k ? `<span class="on">${i}${n}</span>` : `<span>${i}</span>`).join('')}</div>`;
  const chat = (c, app, name, text, when) => `<li><i style="background:${c}">${name[0]}<img src="${base}${app}.svg" alt=""></i><span><b>${name}</b><small>${text}</small></span><small>${when}</small></li>`;
  const row = (b, s) => `<div class="row"><span><b>${b}</b><small>${s}</small></span><i class="switch"><i></i></i></div>`;
  const fact = (b, s) => `<div class="fact"><b>${b}</b><small>${s}</small></div>`;
  root.innerHTML = `
    <div class="pane home"><img class="word" src="${base}wordmark-light.svg" alt=""><svg class="find" viewBox="0 0 24 24"><path d="M10.500 3.500a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM15.700 15.700L21 21"/></svg><div class="spot"></div><div class="state"><h4>With you</h4><i class="switch on"><i></i></i></div><p class="sub">Groq writes, you decide</p>
      <div class="sheet"><p class="only"><b>All</b><span>WhatsApp</span><span>Telegram</span></p><ul>${chat('linear-gradient(#7d8aa3,#47536b)', 'whatsapp', 'Riya', 'dinner at 8 tonight? that new place', '2 min. ago')}${chat('linear-gradient(#c88424,#7d4d0c)', 'whatsapp', 'Goa trip', 'Priya: tickets are booked!!', '1 hr. ago')}${chat('linear-gradient(#2f9f88,#17594c)', 'telegram', 'Ananya', 'ok see you then', 'Yesterday')}</ul></div>${bar(0)}</div>
    <div class="pane style">${TONES.map(t => `<div class="page"><p class="to">To “coming over for the match tonight?”</p><p class="big">${t.reply}</p><p class="tone"><b>${t.name}</b><span>${t.line}</span></p></div>`).join('')}<h4>Style</h4><div class="pips">${TONES.map(() => '<i></i>').join('')}</div>
      <div class="sheet">${row('Suggest before I ask', 'The W opens with a reply when a new message arrives in an open chat.')}${row('Send when I tap a reply', 'A tap also presses send, so check the reply first.')}</div>${bar(1)}</div>
    <div class="pane mem"><h4>${svg('M20 12H4.500M11 5l-7 7 7 7')}${who.name}</h4><p class="tabs"><span>Messages</span><span class="on">What it knows</span><span>Options</span></p>
      <h5>The story so far</h5>${fact(who.story, '')}<h5>Things to remember</h5>${who.facts.map(f => fact(...f)).join('')}</div>`;
  const [home, style, mem] = root.children, show = (p, on) => { const v = on ? 'visible' : 'hidden'; if (p.style.visibility !== v) p.style.visibility = v; return on; };
  const pages = [...style.querySelectorAll('.page')], pips = [...style.querySelectorAll('.pips i')], title = style.querySelector('h4'), facts = [...mem.querySelectorAll('h5, .fact')], spot = home.querySelector('.spot');
  const rgb = c => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16)), mix = (a, b, p) => { const x = rgb(a), y = rgb(b); return `rgb(${x.map((v, i) => Math.round(v + (y[i] - v) * p))})`; };
  return {
    spot,
    home(on, solid = false) { if (show(home, on) && solid && !spot.firstChild) spot.innerHTML = `<img src="${base}w-night.webp" alt="">`; },
    /** tone: 0 to 8, in between while it is being swiped. */
    style(on, tone = 0) {
      if (!show(style, on)) { pages.forEach(p => { p.style.visibility = ''; }); return; }
      const a = Math.max(0, Math.min(TONES.length - 1, Math.floor(tone))), b = Math.min(TONES.length - 1, a + 1), p = tone - a, back = mix(TONES[a].color, TONES[b].color, p), ink = mix(TONES[a].ink, TONES[b].ink, p);
      style.style.background = `radial-gradient(420px 420px at 100% 0, #ffffff38, #ffffff00), ${back}`; title.style.color = pips[0].parentNode.style.color = ink;
      pages.forEach((x, i) => { const off = i - tone, near = Math.abs(off) < 1; x.style.visibility = near ? 'inherit' : 'hidden'; if (near) { x.style.transform = `translateX(${off * 360}px)`; x.style.color = TONES[i].ink; } });
      pips.forEach((x, i) => { const k = Math.max(0, 1 - Math.abs(i - tone)); x.style.width = 5 + 12 * k + 'px'; x.style.opacity = .35 + .65 * k; });
    },
    memory(on, t = 9) { if (show(mem, on)) facts.forEach((c, k) => { const s = t - .2 - k * .12, a = springAt(s, .7, 210); c.style.transform = `translateY(${(1 - a) * 40}px)`; c.style.opacity = Math.min(1, Math.max(0, s / .18)); }); },
  };
};
