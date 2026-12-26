// Runs assets/claim.js against mock store pages. Usage: node tools/claim-script-test/claim.test.js
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const assert = require('assert');

const script = fs.readFileSync(path.join(__dirname, '../../app/src/main/assets/claim.js'), 'utf8');
const EPIC = 'https://store.epicgames.com/p/game';
const GOG = 'https://www.gog.com/en';

const epicPage = ({ loggedIn = true, cta = 'Get', extra = '' } = {}) => `
  <egs-navigation isloggedin="${loggedIn}"></egs-navigation>
  <button onclick="go()" id="cta">${cta}</button><button>Add to Cart</button><button disabled>In Library</button>
  ${extra}
  <script>
    window.gets = 0; window.adds = 0;
    function go() { gets++; cta.disabled = true;
      const c = document.createElement('iframe'); c.src = 'https://newassets.hcaptcha.com/x'; document.body.append(c);
      const f = document.createElement('iframe'); f.id = 'co'; f.src = '/checkout?x=1'; f.width = 900; f.height = 800; document.body.append(f); }
    function done() { adds++; setTimeout(() => { co.remove(); cta.innerText = 'In Library'; }, 300); }
  </script>`;
const checkout = (button, text = '$0.00') => `<p>${text}</p><button onclick="parent.done()">${button}</button>`;

(async () => {
  const browser = await chromium.launch();
  async function run(url, html, { frame = checkout('Add to library'), store = 'epic', options = { epicAutoAccept: true }, max = 12 } = {}) {
    const page = await browser.newPage();
    await page.route('**/*', (r) => {
      const u = new URL(r.request().url());
      const body = u.pathname.startsWith('/checkout') ? frame : u.host.includes('hcaptcha') ? 'x' : html;
      return r.fulfill({ contentType: 'text/html', body });
    });
    await page.goto(url);
    let last;
    for (let i = 0; i < max; i++) {
      last = await page.evaluate(`${script}\nclaimStep('${store}', ${JSON.stringify(options)});`);
      if (/^(OWNED|LOGIN|CAPTCHA|PAID|UNAVAILABLE)/.test(last)) break;
      await page.waitForTimeout(150);
    }
    const counts = await page.evaluate(() => ({ gets: window.gets, adds: window.adds }));
    await page.close();
    return { last, ...counts };
  }
  const tests = {
    'claims a free game, ignoring the invisible captcha frame': async () =>
      assert.deepStrictEqual(await run(EPIC, epicPage()), { last: 'OWNED', gets: 1, adds: 1 }),
    'owned game is not claimed again': async () =>
      assert.deepStrictEqual(await run(EPIC, epicPage({ cta: 'In Library' })), { last: 'OWNED', gets: 0, adds: 0 }),
    'signed out asks for sign-in': async () => {
      const r = await run(EPIC, epicPage({ loggedIn: false })); assert.equal(r.last, 'LOGIN'); assert.equal(r.gets, 0); },
    'visible captcha needs a person': async () => {
      const r = await run(EPIC, epicPage({ extra: '<iframe src="https://newassets.hcaptcha.com/y" width="520" height="570"></iframe>' }));
      assert.equal(r.last, 'CAPTCHA'); assert.equal(r.gets, 0); },
    'paid game is never bought': async () => {
      const r = await run(EPIC, epicPage({ cta: 'Buy Now' })); assert.match(r.last, /^PAID/); assert.equal(r.gets, 0); },
    'checkout with a price stops': async () => {
      const r = await run(EPIC, epicPage(), { frame: checkout('Add to library', 'Total $19.99') });
      assert.match(r.last, /^PAID/); assert.equal(r.adds, 0); },
    'checkout with a zero price continues': async () =>
      assert.equal((await run(EPIC, epicPage(), { frame: checkout('Add to library', 'Total $0.00') })).last, 'OWNED'),
    'checkout without a total waits': async () => {
      const r = await run(EPIC, epicPage(), { frame: checkout('Add to library', 'Checkout') });
      assert.match(r.last, /^WAITING/); assert.equal(r.adds, 0); },
    'epic respects the off switch': async () => {
      const r = await run(EPIC, epicPage(), { options: {}, max: 3 }); assert.match(r.last, /^WAITING/); assert.equal(r.gets, 0); },
    'place order is never pressed': async () => {
      const r = await run(EPIC, epicPage(), { frame: checkout('Place order') });
      assert.match(r.last, /^PAID/); assert.equal(r.adds, 0); },
    'gog banner respects the off switch': async () => {
      const html = '<button selenium-id="giveawayButton" onclick="window.adds=(window.adds||0)+1">Add to library</button>';
      assert.equal((await run(GOG, html, { store: 'gog', max: 3 })).adds, undefined);
      assert.equal((await run(GOG, html, { store: 'gog', max: 3, options: { gogAutoAccept: true } })).adds, 1);
      assert.equal((await run('https://www.gog.com/giveaway/thank-you', 'x', { store: 'gog' })).last, 'OWNED'); },
  };
  let failed = 0;
  for (const [name, test] of Object.entries(tests)) {
    try { await test(); console.log('ok   ' + name); } catch (e) { failed++; console.log('FAIL ' + name + '\n' + e.message); }
  }
  await browser.close();
  process.exit(failed ? 1 : 0);
})();
