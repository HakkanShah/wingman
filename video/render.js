// render.js width height part parts out.mp4: draws one part of the video, 60 frames a second.
// render.js width height still out-folder t t t: only those moments, as pictures.
const { chromium } = require('playwright'), { spawn } = require('child_process'), http = require('http'), fs = require('fs'), path = require('path');
const [w, h] = process.argv.slice(2, 4).map(Number), still = process.argv[4] === 'still', [part, parts] = process.argv.slice(4, 6).map(Number), out = process.argv[still ? 5 : 6], FPS = 60, root = path.join(__dirname, '..');
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.webp': 'image/webp', '.woff2': 'font/woff2' };
const server = http.createServer((q, a) => { const f = path.join(root, path.normalize(decodeURIComponent(q.url.split('?')[0]))); if (!f.startsWith(root)) return a.writeHead(403).end(); fs.readFile(f, (e, d) => e ? a.writeHead(404).end() : a.writeHead(200, { 'content-type': TYPES[path.extname(f)] || 'application/octet-stream' }).end(d)); });
server.listen(0, '127.0.0.1', async () => {
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] }), page = await browser.newPage({ viewport: { width: w, height: h } });
  page.on('pageerror', e => { console.error(e); process.exit(1); }); page.on('console', m => { if (m.type() === 'error') console.error(m.text()); });
  await page.goto(`http://127.0.0.1:${server.address().port}/video/scene.html`); await page.evaluate(() => ready);
  const cdp = await page.context().newCDPSession(page), shot = async t => { await page.evaluate(t => seek(t), t); return Buffer.from((await cdp.send('Page.captureScreenshot', { format: 'jpeg', quality: 96, optimizeForSpeed: true })).data, 'base64'); };
  if (still) { let at = 0; for (const t of process.argv.slice(6).map(Number)) { await page.evaluate(([a, b]) => { for (; a < b; a += 1 / 60) phone.tick(a); }, [at, t]); at = t; fs.writeFileSync(path.join(out, `${w > h ? 'w' : 't'}${t.toFixed(2).padStart(5, '0')}.jpg`), await shot(t)); } } else {
    const all = await page.evaluate(() => LENGTH) * FPS, from = Math.round(all * part / parts), to = Math.round(all * (part + 1) / parts);
    // The chat carries its state along, so walk through what came before.
    await page.evaluate(([n, fps]) => { for (let i = 0; i < n; i++) phone.tick(i / fps); }, [from, FPS]);
    const ff = spawn('ffmpeg', ['-v', 'error', '-y', '-f', 'image2pipe', '-c:v', 'mjpeg', '-r', FPS, '-i', '-', '-vf', 'scale=in_range=pc:out_range=tv:out_color_matrix=bt709,format=yuv420p', '-c:v', 'libx264', '-preset', 'medium', '-crf', '17', '-bf', '0', '-threads', '1', '-colorspace', 'bt709', '-color_primaries', 'bt709', '-color_trc', 'bt709', out], { stdio: ['pipe', 'inherit', 'inherit'] });
    for (let i = from; i < to; i++) if (!ff.stdin.write(await shot(i / FPS))) await new Promise(r => ff.stdin.once('drain', r));
    ff.stdin.end(); await new Promise(r => ff.on('close', r));
  }
  await browser.close(); server.close();
});
