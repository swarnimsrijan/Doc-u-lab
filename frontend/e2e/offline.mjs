// End-to-end check of offline editing through the real UI and services (see frontend/README.md).
// Needs the whole stack running, then:
//   npm run e2e:offline
// The "replaced while offline" checks need collaboration-service to unload idle rooms quickly:
// start it with DOCULAB_COLLAB_IDLE_ROOM_TTL=PT2S and DOCULAB_COLLAB_HOUSEKEEPING_INTERVAL=PT1S,
// and run this with E2E_SHORT_IDLE=1. Without it those checks are skipped.
import { chromium } from '@playwright/test';

const BASE = process.env.E2E_BASE_URL ?? 'http://127.0.0.1:5173';
const SHORT_IDLE = process.env.E2E_SHORT_IDLE === '1';
const results = [];
const check = (name, ok, detail = '') => { results.push(ok); console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ' (' + detail + ')' : ''}`); };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const suffix = Date.now().toString(36);
const PASSWORD = 'ui-e2e-password-1';

async function editorText(page) {
  return page.evaluate(() => [...document.querySelectorAll('.cm-content .cm-line')].map((line) => {
    const copy = line.cloneNode(true);
    copy.querySelectorAll('.cm-ySelectionCaret, .cm-widgetBuffer').forEach((n) => n.remove());
    return copy.textContent;
  }).join('\n'));
}

async function until(fn, ms = 8000) {
  const end = Date.now() + ms;
  while (Date.now() < end) { if (await fn()) return true; await sleep(150); }
  return false;
}

const status = (page) => page.textContent('[data-test=save-status]');
const connection = (page) => page.textContent('[data-test=connection]');

async function login(page, name) {
  await page.goto(`${BASE}/login`);
  await page.fill('input[name=identifier]', name);
  await page.fill('input[name=password]', PASSWORD);
  await page.click('button[type=submit]');
  await page.waitForURL('**/documents');
}

async function typeAtEnd(page, text) {
  await page.click('.cm-content');
  await page.keyboard.press('ControlOrMeta+End');
  await page.keyboard.type(text, { delay: 10 });
}

/** Number of document copies this origin keeps in IndexedDB. */
async function deviceCopies(page) {
  return page.evaluate(() => new Promise((resolve) => {
    const req = indexedDB.open('doculab-offline', 1);
    req.onupgradeneeded = () => req.result.createObjectStore('copies', { keyPath: 'key' });
    req.onsuccess = () => {
      const all = req.result.transaction('copies').objectStore('copies').getAll();
      all.onsuccess = () => resolve(all.result.length);
    };
  }));
}

/** Changes the document's content outside any co-editing session (the REST API). */
async function editOutside(request, name, documentId, content) {
  const auth = await (await request.post(`${BASE}/api/v1/auth/login`, { data: { identifier: name, password: PASSWORD } })).json();
  const headers = { Authorization: `Bearer ${auth.data.accessToken}` };
  const doc = await (await request.get(`${BASE}/api/v1/documents/${documentId}`, { headers })).json();
  const res = await request.put(`${BASE}/api/v1/documents/${documentId}/content`, {
    headers, data: { content, baseRevision: doc.data.revision },
  });
  return res.ok();
}

/** Texts of the document's comments, read from comment-service. */
async function commentTexts(request, name, documentId) {
  const auth = await (await request.post(`${BASE}/api/v1/auth/login`, { data: { identifier: name, password: PASSWORD } })).json();
  const res = await request.get(`${BASE}/api/v1/documents/${documentId}/comments`, {
    headers: { Authorization: `Bearer ${auth.data.accessToken}` },
  });
  const flat = (nodes) => nodes.flatMap((n) => [n.text, ...flat(n.replies)]);
  return flat((await res.json()).data);
}

(async () => {
  const browser = await chromium.launch();
  const ctx = await browser.newContext();
  const consoleErrors = [];
  const watch = (who, p) => p.on('console', (m) => {
    // Failed requests while the network is deliberately off are expected.
    if (m.type() === 'error' && !/ERR_INTERNET_DISCONNECTED|WebSocket connection/.test(m.text())) consoleErrors.push(`${who}: ${m.text()}`);
  });
  const name = `offline${suffix}`;

  let page = await ctx.newPage(); watch('tab1', page);
  await page.goto(`${BASE}/register`);
  await page.fill('input[name=email]', `${name}@example.test`);
  await page.fill('input[name=username]', name);
  await page.fill('input[name=password]', PASSWORD);
  await page.click('button[type=submit]');
  await page.waitForURL('**/documents');
  await page.fill('input[name=title]', 'Train notes');
  await page.selectOption('select[name=type]', 'MARKDOWN');
  await page.click('[data-test=new-document] button[type=submit]');
  await page.waitForURL(/\/documents\/[0-9a-f-]{36}$/);
  const docUrl = page.url();
  const documentId = docUrl.split('/').pop();
  check('live after creating a document', await until(async () => (await connection(page)) === 'live'));

  await typeAtEnd(page, 'Online part.');
  check('online typing is saved', await until(async () => (await status(page)) === 'All changes saved'));

  // 1. Network drops: typing continues and is kept on the device.
  await ctx.setOffline(true);
  check('going offline drops the live session at once', await until(async () => (await connection(page)) !== 'live', 3000),
    await connection(page));
  await typeAtEnd(page, ' Offline part.');
  check('status says edits are kept on this device', await until(async () => (await status(page)) === 'Offline · edits kept on this device'),
    await status(page));
  await sleep(600); // let the device copy be written
  check('the device holds a copy', (await deviceCopies(page)) === 1);

  // 2. The tab is closed while still offline; later the network is back and the document reopened.
  await page.close();
  await ctx.setOffline(false);
  page = await ctx.newPage(); watch('tab2', page);
  await login(page, name); // a new tab has no session yet
  await page.goto(docUrl);
  check('the reopened tab shows the offline part', await until(async () => (await editorText(page)).includes('Online part. Offline part.')),
    JSON.stringify(await editorText(page)));
  check('it syncs and saves', await until(async () => (await connection(page)) === 'live' && (await status(page)) === 'All changes saved', 10000),
    await status(page));

  const other = await browser.newContext();
  const elsewhere = await other.newPage(); watch('device2', elsewhere);
  await login(elsewhere, name);
  await elsewhere.goto(docUrl);
  check('another device gets the offline part from the server', await until(async () => (await editorText(elsewhere)) === 'Online part. Offline part.'),
    JSON.stringify(await editorText(elsewhere)));
  await other.close();

  // 3. A comment written offline waits on the device and is posted once when the network is back.
  await ctx.setOffline(true);
  await page.fill('textarea[name=comment]', 'Written in a tunnel');
  await page.click('[data-test=comment-composer] button[type=submit]');
  check('an offline comment waits on the device', await until(async () =>
    (await page.locator('[data-test=comments-waiting]').count()) === 1 &&
    (await page.textContent('[data-test=comments-waiting]')).includes('Written in a tunnel')));
  await ctx.setOffline(false);
  check('back online it is posted into the thread', await until(async () =>
    (await page.locator('[data-test=comments-waiting]').count()) === 0 &&
    (await page.textContent('[data-test=comments-panel]')).includes('Written in a tunnel'), 10000));
  check('exactly once', (await commentTexts(ctx.request, name, documentId)).filter((t) => t === 'Written in a tunnel').length === 1);

  // 4. Replaced while offline: the offline edits come back as a draft, not merged.
  if (SHORT_IDLE) {
    await ctx.setOffline(true);
    await until(async () => (await connection(page)) !== 'live', 3000);
    await typeAtEnd(page, ' Only on my laptop.');
    await sleep(4000); // the empty room is unloaded from memory
    check('the document is replaced outside the session', await editOutside(ctx.request, name, documentId, 'Replaced by a restore.'));
    await ctx.setOffline(false);
    check('after reconnecting the editor shows the replacement', await until(async () => (await editorText(page)) === 'Replaced by a restore.', 10000),
      JSON.stringify(await editorText(page)));
    check('the offline version is offered as a draft', await until(async () => (await page.locator('[data-test=draft-banner]').count()) === 1));
    await page.click('[data-test=draft-use]');
    check('"Use my version" puts it back', await until(async () => (await editorText(page)).endsWith('Only on my laptop.')),
      JSON.stringify(await editorText(page)));
    check('and it is saved', await until(async () => (await status(page)) === 'All changes saved'));
  } else {
    console.log('SKIP replaced-while-offline checks (set E2E_SHORT_IDLE=1, see the header)');
  }

  // 5. Signing out leaves nothing on the device.
  await page.click('button:has-text("Sign out")');
  await page.waitForURL('**/login');
  check('sign-out deletes the device copies', await until(async () => (await deviceCopies(page)) === 0));

  check('no browser console errors', consoleErrors.length === 0, consoleErrors.slice(0, 3).join(' | '));
  await browser.close();
  console.log(`TOTAL pass=${results.filter(Boolean).length} fail=${results.filter((x) => !x).length}`);
  process.exit(results.every(Boolean) ? 0 : 1);
})().catch((e) => { console.error('ERROR', e.message.split('\n')[0]); process.exit(1); });
