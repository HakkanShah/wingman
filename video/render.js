// render.js width height part parts out.mp4: draws one part of the film, 60 frames a second.
const { chromium } = require('playwright'), { spawn } = require('child_process'), path = require('path');
const [w, h, part, parts] = process.argv.slice(2, 6).map(Number), out = process.argv[6], FPS = 60;
(async () => {
  const browser = await chromium.launch(), page = await browser.newPage({ viewport: { width: w, height: h } });
  page.on('pageerror', e => { console.error(e); process.exit(1); });
  await page.goto('file://' + path.join(__dirname, 'film.html')); await page.evaluate(() => ready);
  const all = await page.evaluate(() => LENGTH) * FPS, from = Math.round(all * part / parts), to = Math.round(all * (part + 1) / parts);
  // The chat carries its state along, so walk through what came before.
  await page.evaluate(([n, fps]) => { for (let i = 0; i < n; i++) phone.tick(i / fps); }, [from, FPS]);
  const ff = spawn('ffmpeg', ['-v', 'error', '-y', '-f', 'image2pipe', '-c:v', 'mjpeg', '-r', FPS, '-i', '-', '-vf', 'scale=in_range=pc:out_range=tv:out_color_matrix=bt709,format=yuv420p', '-c:v', 'libx264', '-preset', 'medium', '-crf', '18', '-bf', '0', '-threads', '1', '-colorspace', 'bt709', '-color_primaries', 'bt709', '-color_trc', 'bt709', out], { stdio: ['pipe', 'inherit', 'inherit'] });
  const cdp = await page.context().newCDPSession(page);
  for (let i = from; i < to; i++) {
    await page.evaluate(t => seek(t), i / FPS);
    const { data } = await cdp.send('Page.captureScreenshot', { format: 'jpeg', quality: 96, optimizeForSpeed: true });
    if (!ff.stdin.write(Buffer.from(data, 'base64'))) await new Promise(r => ff.stdin.once('drain', r));
  }
  ff.stdin.end(); await new Promise(r => ff.on('close', r)); await browser.close();
})();
