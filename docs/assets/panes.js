/* Two pages of the app, alive: what it remembers about someone, and the AI providers. draw(0..) takes seconds since the page opened. */
window.wingmanPanes = phone => {
  const root = phone.el.panes, back = '<svg viewBox="0 0 24 24"><path d="M20 12H4.5M11 5l-7 7 7 7"/></svg>';
  const row = (n, name, sub, on) => `<li><i class="n${on ? ' on' : ''}">${n}</i><span><b>${name}</b><small>${sub}</small></span></li>`;
  root.innerHTML = `
    <div class="pane"><h4>${back}Riya</h4><p class="tabs"><span>Messages</span><span class="on">What it knows</span><span>Options</span></p>
      <div class="card mem"><b>She is vegetarian</b><small>You told Wingman</small></div><div class="card mem"><b>You owe her for the movie tickets</b><small>From your chat</small></div><div class="card mem"><b>She likes a window seat</b><small>From your chat</small></div><div class="card mem"><b>You two joke about being late</b><small>From your chat</small></div></div>
    <div class="pane"><h4>${back}AI providers</h4><p class="say">Replies are written by an AI service using your own key.</p><ul class="card">${row(1, 'Groq', 'Works. Your key is encrypted', 1)}${row(2, 'Google Gemini', 'Next in line')}${row('+', 'OpenRouter', 'Not set up')}${row('+', 'Custom endpoint', 'Not set up')}</ul><div class="card sw"><span><b>Try the next one if one fails</b></span><i class="switch"><i></i></i></div></div>`;
  const panes = [...root.children], parts = panes.map(p => [...p.querySelectorAll('.card')]), knob = root.querySelector('.switch');
  return (which, t, gone = 1) => panes.forEach((p, i) => {
    const on = i === which; p.style.visibility = on ? 'visible' : 'hidden'; if (!on) return;
    p.style.opacity = gone;
    parts[i].forEach((c, k) => { const a = springAt(t - .25 - k * .22, .62, 210); c.style.transform = `translateY(${(1 - a) * 46}px) scale(${.92 + .08 * a})`; c.style.opacity = Math.min(1, Math.max(0, (t - .25 - k * .22) / .15)); });
    const s = i ? springAt(t - 1, .6, 300) : 0; knob.firstChild.style.transform = `translateX(${s * 22}px)`; knob.classList.toggle('on', s > .4);
  });
};
