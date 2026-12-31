/*
 * The Wingman button in a small chat. It follows the shapes and springs of the app (ReplyLine.kt), and runs on a
 * clock that is handed to it: real time on the landing page, frame by frame in the video.
 */
(() => {
  const R = 28, WIDTH = 360, ROW = 40, WHEEL = { w: 196, h: 144 }, BUTTON = { w: 56, h: 56 }, EDGE = 352;
  const NS = 'http://www.w3.org/2000/svg';
  const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
  const lerp = (a, b, p) => a + (b - a) * p;
  const spring = (t, z = .62, k = 260) => {
    if (t <= 0) return 0;
    if (t > 2.5) return 1;
    const w = Math.sqrt(k), d = w * Math.sqrt(1 - z * z);
    return 1 - Math.exp(-z * w * t) * (Math.cos(d * t) + z * w / d * Math.sin(d * t));
  };
  const ease = p => 1 - Math.pow(1 - clamp(p), 3);

  const MARK = '<path class="lead" d="M36.45,50.48 Q33.24,58.67 31.01,50.16 L24.72,26.11 Q22.49,17.60 13.98,19.82 L8.51,21.25 Q0.00,23.47 2.55,31.89 L17.01,79.58 Q19.56,88.00 28.36,88.00 L34.22,88.00 Q43.02,88.00 46.13,79.77 L50.56,68.07 Q53.67,59.84 51.12,51.42 L47.11,38.18 Q44.56,29.76 41.35,37.95 Z"/><path class="wing" d="M47.53,24.06 Q44.98,15.64 53.50,13.42 L58.95,12.00 Q67.47,9.78 69.70,18.29 L75.99,42.33 Q78.22,50.84 81.43,42.65 L92.61,14.06 Q95.82,5.87 104.33,3.65 L109.80,2.22 Q118.31,0.00 115.20,8.23 L91.11,71.95 Q88.00,80.18 79.20,80.18 L73.33,80.18 Q64.53,80.18 61.98,71.76 Z"/>';
  const icon = d => `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${d}"/></svg>`;
  const SEND = '<svg viewBox="0 0 24 24" aria-hidden="true"><path style="fill:currentColor;stroke:none" d="M4.2 4.3c-.5-1.2.6-2.3 1.8-1.8l14.6 7.9c1.3.7 1.3 2.5 0 3.2L6 21.5c-1.2.5-2.3-.6-1.8-1.8L7 13l7-1-7-1z"/></svg>';

  const MODES = [
    ['Like me', ['yes, 8 works. meet you outside the station?', 'in! see you at 8', 'could we do 8:30? stuck at work till late']],
    ['Short', ['yep, 8', 'in', 'ok where?']],
    ['Funny', ['yes. I skipped lunch for this exact text', '8 sharp. so 8:20, you know me', "if there's garlic bread I'm already there"]],
    ['Sarcastic', ['wow, a plan. who are you and where is Riya', 'let me check my very busy schedule of nothing', 'a new place? what did the old one do to you']],
    ['Savage', ["you're paying, so obviously yes", '8? you have never been on time in your life', "sure, someone has to bring the personality"]],
    ['Casual', ['yeah sounds good, see you at 8', "I'm down. send me the place", 'cool, 8 it is']],
    ['Polite', ["That sounds lovely. 8 works well for me", "Thanks for asking, I'd love to come", 'I would love to. Shall I book a table?']],
    ['Direct', ['Yes. 8. Send me the location', '8 works. Book it', 'Yes. Who else is coming?']],
    ['Professional', ['8 PM works for me. Please share the location', 'Confirmed for 8 PM. See you there', 'I can join at 8 PM. Shall I reserve a table?']],
  ].map(([label, replies]) => ({ label, replies }));

  /** The outline of the glass: a pill, or a drop that thins in the middle while it is being pulled. */
  function outline(l, t, w, h, neck) {
    const r = Math.min(R, w / 2, h / 2), x = l + w, y = t + h, straight = w - 2 * r;
    const dip = straight > r ? neck * h * 1.33 : 0, a = straight * .35, b = straight * .65;
    return `M${l + r},${t}C${l + r + a},${t + dip} ${l + r + b},${t + dip} ${x - r},${t}A${r},${r} 0 0 1 ${x},${t + r}L${x},${y - r}A${r},${r} 0 0 1 ${x - r},${y}C${l + r + b},${y - dip} ${l + r + a},${y - dip} ${l + r},${y}A${r},${r} 0 0 1 ${l},${y - r}L${l},${t + r}A${r},${r} 0 0 1 ${l + r},${t}Z`;
  }

  let ids = 0;

  class Phone {
    constructor(root, { height = 780, button = 470, name = 'Riya', deep = 0 } = {}) {
      this.root = root; this.now = 0; this.queue = []; this.by = button; this.height = height;
      this.kind = 'button'; this.from = { ...BUTTON, kind: 'button' }; this.to = { ...BUTTON, kind: 'button' }; this.t0 = -9;
      this.mode = 0; this.at = 0; this.stepAt = -9; this.stepFrom = null; this.stepDir = 1;
      this.turnFrom = 0; this.turnTo = 0; this.turnAt = -9; this.dragTurn = null; this.pressed = -9; this.msgs = []; this.on = {};
      this.finger = { x: 300, y: 640, a: 0 }; this.fingerFrom = { ...this.finger }; this.fingerTo = { ...this.finger }; this.fingerAt = -9; this.fingerFor = 1; this.touch = -9;
      const id = this.id = 'g' + ids++;
      root.classList.add('phone'); root.style.setProperty('--h', height + 'px');
      root.innerHTML = `
        <div class="ph-device">
        ${Array.from({ length: deep }, (_, i) => `<i class="ph-side${i === deep - 1 ? ' last' : ''}" style="transform:translateZ(${-1.5 * (i + 1)}px)"></i>`).join('')}
        ${deep ? `<div class="ph-back" style="transform:translateZ(${-1.5 * deep - .5}px) rotateY(180deg)"><i class="ph-lenses"><i></i><i></i></i><svg viewBox="0 0 118.3 88">${MARK}</svg></div>` : ''}
        <i class="ph-key"></i><i class="ph-key low"></i><div class="ph-bezel"></div>
        <div class="ph-screen">
          <div class="ph-status"><b>7:42</b><i class="ph-eye"></i><svg viewBox="0 0 46 14" aria-hidden="true"><path d="M1 12.5L13 .8V12.5z"/><rect x="22" y="1.5" width="21" height="11" rx="3.5" fill="none" stroke="currentColor" stroke-width="1.4"/><rect x="24.2" y="3.7" width="13" height="6.6" rx="1.8"/><rect x="44" y="5" width="1.8" height="4" rx=".9"/></svg></div>
          <div class="ph-head"><i class="ph-face">${name[0]}</i><b>${name}</b></div>
          <div class="ph-chat"></div>
          <div class="ph-box"><div class="ph-field"><span class="ph-hint">Message</span><span class="ph-text"></span><i class="ph-caret"></i></div><button class="ph-send" type="button" aria-label="Send" tabindex="-1">${SEND}</button></div>
          <svg class="ph-glass" viewBox="0 0 ${WIDTH} ${height}" aria-hidden="true">
            <defs>
              <linearGradient id="${id}b" x1="0" y1="0" x2="0" y2="1"><stop stop-color="#1b1b22"/><stop offset="1" stop-color="#08080a"/></linearGradient>
              <linearGradient id="${id}r" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#fff" stop-opacity=".85"/><stop offset=".3" stop-color="#fff" stop-opacity=".22"/><stop offset=".68" stop-color="#fff" stop-opacity=".12"/><stop offset="1" stop-color="#fff" stop-opacity=".6"/></linearGradient>
              <radialGradient id="${id}g"><stop stop-color="#fff" stop-opacity=".5"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>
              <clipPath id="${id}c"><path/></clipPath>
            </defs>
            <path class="shade"/><path class="body" fill="url(#${id}b)"/>
            <g clip-path="url(#${id}c)"><path class="glow"/><ellipse class="glint" ry="15" fill="url(#${id}g)"/><path class="rim" stroke="url(#${id}r)"/></g>
          </svg>
          <div class="ph-writing"><b></b><i></i><i></i><i></i></div>
          <button class="ph-reply" type="button" tabindex="-1"><span></span><span></span></button>
          <div class="ph-dots"><i></i><i></i><i></i></div>
          <div class="ph-wheel"><div class="ph-lens"></div>${MODES.map(m => `<span>${m.label}</span>`).join('')}</div>
          <div class="ph-tools"><button type="button" data-do="others" aria-label="Other replies" tabindex="-1">${icon('M20 11A8 8 0 1 0 18.2 17M20 5v6h-6')}</button><button type="button" data-do="pen" aria-label="Say what you want" tabindex="-1">${icon('M5 19l1-4.2L16.5 4.3a1.5 1.5 0 0 1 2.1 0l1.1 1.1a1.5 1.5 0 0 1 0 2.1L9.2 18z')}</button><button type="button" data-do="close" aria-label="Close" tabindex="-1">${icon('M6 6l12 12M18 6L6 18')}</button></div>
          <button class="ph-w" type="button" aria-label="Wingman, suggest a reply"><i class="ph-solid"></i></button>
          <div class="ph-keys" aria-hidden="true">${['qwertyuiop', 'asdfghjkl', '<zxcvbnm>', ', .'].map((r, i) => `<div>${[...r].map(c => `<i data-c="${c}">${c === '<' ? '' : c === '>' ? '' : c}</i>`).join('')}</div>`).join('')}</div>
          <div class="ph-panes"></div><i class="ph-home"></i>
          <div class="ph-finger"></div>
        </div><div class="ph-glare"></div></div>`;
      const q = s => root.querySelector(s);
      this.el = { chat: q('.ph-chat'), text: q('.ph-text'), hint: q('.ph-hint'), caret: q('.ph-caret'), send: q('.ph-send'), writing: q('.ph-writing'), reply: q('.ph-reply'), dots: q('.ph-dots'), wheel: q('.ph-wheel'), lens: q('.ph-lens'), tools: q('.ph-tools'), w: q('.ph-w'), solid: q('.ph-solid'), finger: q('.ph-finger'), glint: q('.glint'), glass: q('.ph-glass'), box: q('.ph-box'), keys: q('.ph-keys'), panes: q('.ph-panes'), glare: q('.ph-glare'), back: q('.ph-back') };
      this.kb = [0, 0, -9]; this.keyAt = {};
      this.paths = [...root.querySelectorAll('.ph-glass path')]; this.words = [...this.el.reply.children];
      this.rows = [...this.el.wheel.querySelectorAll('span')]; this.dots = [...this.el.dots.children];
      this.measure = document.createElement('div'); this.measure.className = 'ph-measure'; q('.ph-screen').append(this.measure);
      this.el.w.style.top = this.by - R + 'px';
    }

    after(dt, fn) { this.queue.push({ t: this.now + dt, fn }); this.queue.sort((a, b) => a.t - b.t); }

    size(text, width) {
      this.measure.style.maxWidth = width + 'px'; this.measure.textContent = text;
      // Tight around wrapped words, like the app.
      const range = document.createRange(); range.selectNodeContents(this.measure);
      const k = this.measure.getBoundingClientRect(), scale = k.width / this.measure.offsetWidth || 1;
      let w = 0; for (const r of range.getClientRects()) w = Math.max(w, r.width / scale);
      return { w: Math.ceil(w) + 1, h: this.measure.offsetHeight };
    }

    go(kind, size) {
      const s = this.seen || BUTTON;
      this.from = { w: s.w, h: s.h, cy: s.cy, kind: this.kind }; this.to = { ...size, kind }; this.kind = kind; this.t0 = this.now;
      this.root.dataset.kind = kind; this.on.kind?.(kind);
    }

    say(side, text) {
      const el = document.createElement('div'); el.className = 'ph-msg ' + side; el.innerHTML = '<span></span>'; el.firstChild.textContent = text;
      this.el.chat.append(el); this.msgs.push({ el, t: this.now });
    }
    /** Brings the keyboard up or puts it away. */
    keyboard(up) { this.kb = [lerp(this.kb[0], this.kb[1], ease((this.now - this.kb[2]) / .3)), up ? 1 : 0, this.now]; }
    key(c) { this.keyAt[c] = this.now; }
    clear() { this.el.chat.textContent = ''; this.msgs = []; this.type(''); }
    type(text) { this.typed = text; this.el.text.textContent = text; this.typedAt = this.now; }

    replies() { return MODES[this.mode].replies; }
    fit() { const s = this.size(this.replies()[this.at], 236); this.text = s; return { w: Math.min(324, s.w + 91), h: Math.max(56, s.h + 18) }; }

    /** Writes replies in the mode in use, then shows the first. */
    write(wait = .85) {
      this.el.writing.firstChild.textContent = MODES[this.mode].label;
      this.go('writing', { w: this.size(MODES[this.mode].label, 200).w + 138, h: 56 });
      const run = this.run = (this.run || 0) + 1;
      this.after(wait, () => { if (this.run === run && this.kind === 'writing') { this.at = 0; this.stepFrom = null; this.show(); } });
    }
    show() { const s = this.fit(); this.words[0].textContent = this.replies()[this.at]; this.words[1].textContent = ''; this.go('reply', s); this.el.reply.setAttribute('aria-label', 'Use this reply: ' + this.replies()[this.at]); this.on.reply?.(this.replies()[this.at]); }
    step(d) {
      if (this.kind !== 'reply') return;
      const n = this.replies().length, old = this.replies()[this.at]; this.at = (this.at + d + n) % n; this.stepAt = this.now; this.stepDir = d;
      this.show(); this.words[1].textContent = old; this.stepFrom = old;
    }
    close() { this.run = (this.run || 0) + 1; this.go('button', BUTTON); }
    use() { if (this.kind !== 'reply') return; this.type(this.replies()[this.at]); this.close(); this.on.used?.(); }
    send() { if (!this.typed) return; const t = this.typed; this.type(''); this.say('me', t); this.sentAt = this.now; this.on.sent?.(t); }
    open() { this.turnFrom = this.turnTo = this.mode; this.turnAt = -9; this.dragTurn = null; this.go('wheel', WHEEL); }
    spin(to) { this.turnFrom = this.turn(); this.turnTo = to; this.turnAt = this.now; this.dragTurn = null; }
    turn() { return this.dragTurn ?? lerp(this.turnFrom, this.turnTo, spring(this.now - this.turnAt, .7, 220)); }
    pick(to = this.turnTo) { const n = MODES.length; this.mode = ((Math.round(to) % n) + n) % n; this.on.mode?.(this.mode); this.write(); }
    press() { this.pressed = this.now; }
    move(x, y, dur = .5, a = 1) { this.fingerFrom = { ...this.finger }; this.fingerTo = { x, y, a }; this.fingerAt = this.now; this.fingerFor = dur; }
    tapFinger() { this.touch = this.now; }

    tick(now) {
      while (this.queue.length && this.queue[0].t <= now) { const e = this.queue.shift(); this.now = Math.max(this.now, e.t); e.fn(); }
      this.now = now; this.draw();
    }

    draw() {
      const t = this.now, p = spring(t - this.t0), on = clamp(p), e = this.el, small = this.from.kind === 'button';
      const part = (a, b) => lerp(a, b, on);
      const give = small && this.to.kind !== 'button' ? clamp(p - 1, 0, .12) * 60 : 0;
      const w = part(this.from.w, this.to.w) - give, h = part(this.from.h, this.to.h);
      const mid = k => k.kind === 'wheel' ? this.by : this.by + R - k.h / 2;
      const cy = part(this.from.cy ?? mid(this.from), mid(this.to));
      this.seen = { w, h, cy };
      const l = EDGE - w, top = cy - h / 2, neck = small && this.to.kind !== 'button' ? Math.sin(Math.PI * on) * .17 : 0;
      const d = outline(l, top, w, h, neck);
      if (d !== this.drawn) { this.drawn = d; for (const x of this.paths) x.setAttribute('d', d); }
      const wheelLean = this.kind === 'wheel' ? (this.turn() - this.turnFrom) * .05 : 0;
      e.glint.setAttribute('cx', l + w * (lerp(small ? 1 : .24, .24, on) + wheelLean)); e.glint.setAttribute('cy', top); e.glint.setAttribute('rx', w * .16 + 12);
      const words = clamp((p - .4) / .5), gone = 1 - clamp((t - this.t0) / .12);
      const a = k => this.kind === k ? words : this.from.kind === k ? gone : 0;
      const show = (el, v) => { el.style.opacity = v; el.style.visibility = v > 0 ? 'visible' : 'hidden'; };

      // Writing
      show(e.writing, a('writing')); e.writing.style.transform = `translate(${l + 22}px,${cy - 12}px)`;
      [...e.writing.children].slice(1).forEach((x, i) => { const k = Math.max(0, Math.cos((t * 1.1 - i * .2) * 2 * Math.PI)); x.style.opacity = .3 + .7 * k; x.style.transform = `translateY(${-2.5 * k}px)`; });

      // Reply, and the one that leaves
      const reply = this.kind === 'reply' && this.from.kind === 'reply' ? 1 : a('reply');
      show(e.reply, reply); e.reply.style.transform = `translate(${l + 18}px,${top}px)`; e.reply.style.width = Math.max(0, w - 91) + 'px'; e.reply.style.height = h + 'px';
      const s = ease((t - this.stepAt) / .34), going = this.stepFrom != null && s < 1;
      this.words[0].style.cssText = going ? `transform:translateY(calc(-50% + ${(1 - s) * 26 * this.stepDir}px));opacity:${s}` : 'transform:translateY(-50%);opacity:1';
      this.words[1].style.cssText = going ? `transform:translateY(calc(-50% - ${s * 26 * this.stepDir}px));opacity:${1 - s * 1.6}` : 'opacity:0';
      const width = this.text ? this.text.w + 1 + 'px' : 'auto'; this.words[0].style.width = width; this.words[1].style.width = '236px';
      show(e.dots, reply); e.dots.style.transform = `translate(${EDGE - 63}px,${cy - 11.5}px)`;
      this.dots.forEach((x, i) => x.classList.toggle('on', i === this.at));

      // Wheel
      const wh = a('wheel'); show(e.wheel, wh); show(e.tools, wh);
      e.wheel.style.transform = `translate(${l + 8}px,${cy - WHEEL.h / 2}px)`; e.tools.style.transform = `translateY(${cy - WHEEL.h / 2}px)`;
      if (wh > 0) {
        const turn = this.turn(), n = MODES.length, near = ((Math.round(turn) % n) + n) % n, between = Math.abs(turn - Math.round(turn));
        e.lens.style.transform = `translateY(-50%) scale(${1 - between * .16},${1 + between * .26})`;
        this.rows.forEach((x, i) => {
          let away = (((i - turn) % n) + n) % n; if (away > n / 2) away -= n;
          const k = Math.abs(away);
          x.style.transform = `translateY(calc(-50% + ${away * ROW * (1 - k * .05)}px)) scale(${Math.max(.5, 1.08 - k * .13)})`;
          x.style.opacity = clamp(1 - Math.pow(k, 2.5) * .55); x.classList.toggle('on', i === near);
        });
        if (this.lastNear !== near) { if (this.lastNear != null) this.on.tick?.(); this.lastNear = near; }
      }

      // The W stays put while the glass flows out of it.
      const press = t - this.pressed, squeeze = press < .09 ? 1 - press / .09 * .1 : .9 + .1 * spring(press - .09, .4, 420);
      e.w.style.transform = `scale(${this.pressed < 0 ? 1 : squeeze})`; e.w.style.opacity = this.kind === 'wheel' ? 1 - words : this.from.kind === 'wheel' ? words : 1;
      // It turns once around itself when tapped, picture by picture.
      const at = this.pressed < 0 ? 0 : ((Math.round(spring(press, .5, 42) * 48) % 48) + 48) % 48;
      if (at !== this.side) { this.side = at; e.solid.style.backgroundPosition = `${at % 8 / 7 * 100}% ${(at >> 3) / 5 * 100}%`; }
      e.w.style.pointerEvents = this.kind === 'wheel' ? 'none' : '';

      const up = lerp(this.kb[0], this.kb[1], ease((t - this.kb[2]) / .3));
      e.box.style.transform = up ? `translateY(${-up * 236}px)` : ''; e.keys.style.transform = `translateY(${(1 - up) * 276}px)`; e.keys.style.visibility = up > 0 ? 'visible' : 'hidden';
      if (up) for (const x of e.keys.querySelectorAll('i')) { const at = this.keyAt[x.dataset.c]; x.classList.toggle('hit', at != null && t - at >= 0 && t - at < .11); }

      for (const m of this.msgs) { const k = spring(t - m.t, .7, 300); m.el.style.transform = `translateY(${(1 - k) * 18}px) scale(${.86 + .14 * k})`; m.el.style.opacity = clamp((t - m.t) / .12); }
      e.hint.style.display = this.typed ? 'none' : ''; e.caret.style.opacity = this.typed && (t - this.typedAt) % 1 < .55 ? 1 : 0;
      e.send.classList.toggle('on', !!this.typed);
      const inbox = this.typed ? spring(t - this.typedAt, .6, 300) : 1; e.text.style.transform = this.pop === false ? '' : `translateY(${(1 - inbox) * 10}px)`;

      const f = ease((t - this.fingerAt) / this.fingerFor), F = this.fingerFrom, G = this.fingerTo;
      this.finger = { x: lerp(F.x, G.x, f), y: lerp(F.y, G.y, f), a: lerp(F.a, G.a, f) };
      const ring = t - this.touch, dip = ring < .28 ? 1 - .2 * Math.sin(Math.PI * clamp(ring / .28)) : 1;
      e.finger.style.cssText = `transform:translate(${this.finger.x - 17}px,${this.finger.y - 17}px) scale(${dip});opacity:${this.finger.a};--ring:${clamp(ring / .5)}`;
    }
  }
  Object.assign(window, { Phone, WingmanModes: MODES, WingmanMark: MARK, springAt: spring, easeOut: ease, WHEEL_ROW: ROW });
})();
