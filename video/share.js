/*
 * Makes docs/assets/share.jpg, the picture shown when someone shares the link: the top of the real page in the dark,
 * without the bar, with the puppy talking. Serve docs/ on port 8123, then: node video/share.js out.png
 * It takes a few pictures while the puppy moves. Keep the best one as a JPEG of 1200 x 630.
 */
const SAYS = "Don't overthink it. *I've got your reply*"; // for everyone, wherever they are
const { chromium } = require('playwright'), out = process.argv[2] || 'share.png';
const LOOK = `
  html { font-size: 16px !important; } body { overflow: hidden; background: radial-gradient(620px 560px at 885px 330px, #c43a1f, #6a2212b0 46%, transparent), radial-gradient(760px 700px at -4% 58%, #24308a, transparent), radial-gradient(700px 500px at 104% 104%, #5a1c10, transparent), #0b0b0c !important; }
  .top, .skip, main > :not(.hero), footer, .fine, #mood { display: none !important; }
  .hero { position: relative; display: block !important; min-height: 0 !important; width: 1200px; height: 630px; margin: 0 !important; padding: 0 !important; }
  .words { position: absolute; left: 64px; top: 44px; width: 600px; } .brand-line { height: 24px; width: auto; margin-bottom: 30px; }
  h1 { width: 5.2em; font-size: 104px !important; line-height: .95 !important; } .hero .lead { font-size: 25px !important; line-height: 1.35 !important; margin: 22px 0 26px !important; max-width: 18em; text-wrap: balance; color: #ece7e6 !important; }
  .act { gap: 0 !important; } .act .get { font-size: 24px; padding: 23px 36px; } .apps { margin: 0 !important; position: absolute; left: 372px; bottom: 19px; gap: 14px !important; font-size: 0 !important; } .apps img { width: 38px !important; height: 38px !important; }
  .alive { position: absolute; right: 12px; top: 30px; width: 610px; display: grid; } #alive, #bubble { width: 610px !important; aspect-ratio: 1 / .96 !important; }
  .cloud { left: 53% !important; bottom: 76% !important; max-width: 440px !important; } .cloud p { font-size: 27px !important; padding: 19px 30px !important; }`;
(async () => {
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const page = await browser.newPage({ viewport: { width: 1200, height: 630 }, deviceScaleFactor: 2 });
  await page.route(/vercel\.app|api\.github/, r => r.abort()); await page.route(/alive\.js/, async r => { const got = await r.fetch(); await r.fulfill({ response: got, body: (await got.text()).replace("'I write *just like you*, in your own language'", JSON.stringify(SAYS)) }); });
  await page.goto('http://localhost:8123/'); await page.addStyleTag({ content: LOOK });
  await page.evaluate(() => {
    document.documentElement.dataset.turn = 'share'; // keeps the picture of the puppy sharp, however slow it is drawn here
    const w = new Image(); w.src = 'assets/wordmark-light.svg'; w.className = 'brand-line'; document.querySelector('.words').prepend(w);
    document.querySelector('.lead').textContent = 'It reads the chat and hands you a reply that sounds like you.'; dispatchEvent(new Event('resize'));
  });
  await page.waitForSelector('#alive.on'); await page.waitForTimeout(2500); const at = [895, 300], says = () => page.innerText('#bubble p');
  await page.mouse.click(...at); await page.waitForSelector('#bubble.on', { timeout: 60000 }); await page.waitForTimeout(2500);
  // It looks at whoever sees the picture. The third touch makes it say the right thing, jump and pant.
  for (let i = 0; i < 6 && !(await says()).includes('overthink'); i++) { await page.mouse.click(...at); await page.mouse.move(640, 330); await page.waitForTimeout(i ? 1200 : 2200); }
  for (let i = 0; i < 9; i++) { await page.screenshot({ path: out.replace('.png', `-${i}.png`) }); await page.waitForTimeout(80); }
  await browser.close();
})();
