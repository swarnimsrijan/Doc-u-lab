// End-to-end check: two people in two browser sessions co-editing through the real UI and services.
// Needs the whole stack running (see frontend/README.md), then:
//   npx playwright install chromium-headless-shell   # once
//   npm run e2e
import { chromium } from '@playwright/test';

const BASE = process.env.E2E_BASE_URL ?? 'http://127.0.0.1:5173';
const OUT = process.env.E2E_SCREENSHOTS; // optional directory for screenshots
const results = [];
const check = (name, ok, detail = '') => { results.push(ok); console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ' (' + detail + ')' : ''}`); };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const suffix = Date.now().toString(36);

async function editorText(page) {
  return page.evaluate(() => [...document.querySelectorAll('.cm-content .cm-line')].map((line) => {
    const copy = line.cloneNode(true);
    copy.querySelectorAll('.cm-ySelectionCaret, .cm-widgetBuffer').forEach((n) => n.remove());
    return copy.textContent;
  }).join('\n'));
}

async function register(page, name) {
  await page.goto(`${BASE}/register`);
  await page.fill('input[name=email]', `${name}@example.test`);
  await page.fill('input[name=username]', name);
  await page.fill('input[name=password]', 'ui-e2e-password-1');
  await page.click('button[type=submit]');
  await page.waitForURL('**/documents');
}

async function until(fn, ms = 8000) {
  const end = Date.now() + ms;
  while (Date.now() < end) { if (await fn()) return true; await sleep(150); }
  return false;
}

(async () => {
  const browser = await chromium.launch();
  const ctxA = await browser.newContext(); const ctxB = await browser.newContext();
  const a = await ctxA.newPage(); const b = await ctxB.newPage();
  const consoleErrors = [];
  for (const [who, p] of [['alice', a], ['bob', b]]) p.on('console', (m) => m.type() === 'error' && consoleErrors.push(`${who}: ${m.text()}`));
  const alice = `alice${suffix}`, bob = `bob${suffix}`;

  await register(a, alice); await register(b, bob);
  check('both register through the UI and land on Documents', true);

  await a.fill('input[name=title]', 'Team notes');
  await a.selectOption('select[name=type]', 'MARKDOWN');
  await a.click('[data-test=new-document] button[type=submit]');
  await a.waitForURL(/\/documents\/[0-9a-f-]{36}$/);
  const docUrl = a.url();
  check('alice creates a document', (await a.textContent('[data-test=doc-title]')) === 'Team notes');
  check('alice is live', await until(async () => (await a.textContent('[data-test=connection]')) === 'live'));

  await a.click('[data-test=tab-share]');
  await a.fill('input[name=share-identifier]', bob);
  await a.selectOption('select[name=share-role]', 'EDITOR');
  await a.click('[data-test=share-form] button[type=submit]');
  check('alice shares with bob as editor', await until(async () => (await a.textContent('[data-test=share-panel]')).includes(bob)));

  await b.goto(`${BASE}/documents`);
  check('bob sees the shared document in his list', await until(async () => (await b.textContent('body')).includes('Team notes')));
  await b.click('text=Team notes');
  await b.waitForURL(docUrl);
  check('bob is live', await until(async () => (await b.textContent('[data-test=connection]')) === 'live'));
  check('each sees the other present', await until(async () =>
    (await a.locator(`[data-test=presence] [title="${bob}"]`).count()) === 1 && (await b.locator(`[data-test=presence] [title="${alice}"]`).count()) === 1));

  // Type at the same time in both browsers.
  await a.click('.cm-content'); await b.click('.cm-content');
  await a.keyboard.press('ControlOrMeta+Home'); await b.keyboard.press('ControlOrMeta+End');
  await Promise.all([a.keyboard.type('Hello from Alice. ', { delay: 15 }), b.keyboard.type('Bob was here.', { delay: 15 })]);
  const converged = await until(async () => (await editorText(a)) === (await editorText(b)));
  const text = await editorText(a);
  check('typing at the same time converges in both browsers', converged && text.includes('Hello from Alice. ') && text.includes('Bob was here.'), JSON.stringify(text));
  check('bob sees alice\'s cursor', (await b.locator('.cm-ySelectionCaret').count()) >= 1);
  check('both show "All changes saved"', await until(async () =>
    (await a.textContent('[data-test=save-status]')) === 'All changes saved' && (await b.textContent('[data-test=save-status]')) === 'All changes saved'));
  await b.reload();
  check('after reload bob gets the same text back', await until(async () => (await editorText(b)) === text), JSON.stringify(await editorText(b)));

  // Comments
  await b.fill('textarea[name=comment]', 'Can we add a summary?');
  await b.selectOption('select[name=comment-type]', 'DOUBT');
  await b.click('[data-test=comment-composer] button[type=submit]');
  check('bob comments', await until(async () => (await b.textContent('[data-test=comments-panel]')).includes('Can we add a summary?')));
  await a.reload();
  check('alice sees the comment with bob\'s name', await until(async () => {
    const t = await a.textContent('[data-test=comments-panel]'); return t.includes('Can we add a summary?') && t.includes(bob);
  }));

  // Versions: publish, change, restore for everyone
  check('alice is live again', await until(async () => (await a.textContent('[data-test=connection]')) === 'live'));
  await a.click('[data-test=tab-versions]');
  await a.fill('input[name=change-summary]', 'first draft');
  await a.click('[data-test=publish-form] button[type=submit]');
  check('alice publishes v1', await until(async () => (await a.textContent('[data-test=versions-panel]')).includes('v1')));
  await a.click('.cm-content'); await a.keyboard.press('ControlOrMeta+End'); await a.keyboard.type(' Extra line.', { delay: 10 });
  check('the extra line reaches bob', await until(async () => (await editorText(b)).includes('Extra line.')));
  await a.click('[data-test=versions-panel] button:has-text("View")');
  await a.click('button:has-text("Restore into the editor")');
  check('restoring v1 updates bob\'s editor too', await until(async () => (await editorText(b)) === text), JSON.stringify(await editorText(b)));

  if (OUT) {
    await a.screenshot({ path: `${OUT}/alice.png`, fullPage: true });
    await b.screenshot({ path: `${OUT}/bob.png`, fullPage: true });
  }
  check('no browser console errors', consoleErrors.length === 0, consoleErrors.slice(0, 3).join(' | '));
  await browser.close();
  console.log(`TOTAL pass=${results.filter(Boolean).length} fail=${results.filter((x) => !x).length}`);
  process.exit(results.every(Boolean) ? 0 : 1);
})().catch((e) => { console.error('ERROR', e.message.split('\n')[0]); process.exit(1); });
