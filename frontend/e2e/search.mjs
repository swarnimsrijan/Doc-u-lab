// Global search against the running stack (Postgres, user-, document-service, `npm run dev`).
// Creates two throwaway users and three documents through the API, then searches in the browser.
import { chromium } from '@playwright/test';

const BASE = process.env.E2E_BASE_URL ?? 'http://127.0.0.1:5173';
const PASSWORD = 'Passw0rd!long-e2e';
const tag = Math.random().toString(36).slice(2, 8);
const word = `zq${tag}`; // a word no other document contains
let passed = 0;
let failed = 0;

function check(name, ok) {
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}`);
  ok ? passed++ : failed++;
}

async function api(request, method, path, token, data) {
  const res = await request.fetch(`${BASE}${path}`, { method, data, headers: token ? { Authorization: `Bearer ${token}` } : {} });
  const text = await res.text();
  return { status: res.status(), body: text ? JSON.parse(text) : {} };
}

async function register(request, name) {
  const r = await api(request, 'POST', '/api/v1/auth/register', null, { email: `${name}@example.test`, username: name, password: PASSWORD });
  if (!r.body.data) throw new Error(`could not register ${name} (${r.status})`);
  return r.body.data;
}

const browser = await chromium.launch();
const errors = [];
try {
  const context = await browser.newContext();
  const request = context.request;
  const alice = await register(request, `alice_${tag}`);
  const bob = await register(request, `bob_${tag}`);
  const create = async (who, title, content) =>
    (await api(request, 'POST', '/api/v1/documents', who.accessToken, { type: 'MARKDOWN', title, content })).body.data.documentId;
  const plan = await create(alice, `Roadmap ${word}`, 'Nothing special in here.');
  const notes = await create(alice, 'Meeting notes', `We agreed the ${word} rollout ships in <b>March</b>.`);
  await create(bob, `Bob's ${word} draft`, 'not shared');

  const page = await context.newPage();
  page.on('pageerror', (e) => errors.push(e.message));
  page.on('console', (m) => m.type() === 'error' && errors.push(m.text()));
  await page.goto(`${BASE}/login`);
  await page.fill('input[name=identifier]', alice.user.username);
  await page.fill('input[name=password]', PASSWORD);
  await page.click('button[type=submit]');
  await page.waitForURL(/\/documents/);

  await page.fill('[data-test=search-input]', `  ${word.slice(0, 6)}  `);
  await page.press('[data-test=search-input]', 'Enter');
  await page.waitForURL(/\/search\?q=/);
  await page.waitForSelector('[data-test=search-results]');
  const titles = await page.locator('[data-test=search-results] .title').allInnerTexts();
  check('a prefix finds both of alice\'s documents', titles.length === 2);
  check('the title match ranks first', titles[0] === `Roadmap ${word}`);
  check('bob\'s unshared document is not listed', !titles.some((t) => t.startsWith('Bob')));
  check('the count is shown', (await page.locator('[data-test=search-count]').innerText()) === '2 documents');
  const snippet = page.locator('[data-test=search-results] li', { hasText: 'Meeting notes' }).locator('[data-test=search-snippet]');
  check('the matched word is highlighted', (await snippet.locator('mark').allInnerTexts()).includes(word));
  check('content is shown as text, not HTML', (await snippet.innerText()).includes('<b>March') && !(await snippet.locator('b').count()));

  await page.fill('[data-test=search-input]', `${word} rollout`);
  await page.press('[data-test=search-input]', 'Enter');
  await page.waitForFunction(() => document.querySelector('[data-test=search-count]')?.textContent === '1 document');
  check('every word must match', (await page.locator('[data-test=search-results] .title').allInnerTexts())[0] === 'Meeting notes');

  await page.click('[data-test=search-results] .title');
  await page.waitForURL(new RegExp(`/documents/${notes}`));
  check('a result opens its document', true);
  await page.goBack();
  await page.waitForSelector('[data-test=search-results]');
  check('back keeps the query in the box', (await page.inputValue('[data-test=search-input]')) === `${word} rollout`);

  await page.goto(`${BASE}/search?q=${encodeURIComponent('&|!:*')}`);
  await page.waitForSelector('.empty');
  check('punctuation-only searches find nothing without an error', !(await page.locator('[role=alert]').count()));

  await api(request, 'PUT', `/api/v1/documents/${plan}/collaborators/${bob.user.userId}`, alice.accessToken, { role: 'READER' });
  const bobSees = await api(request, 'GET', `/api/v1/documents/search?q=${word}`, bob.accessToken);
  check('sharing makes it searchable for bob', bobSees.body.data.totalElements === 2);
  check('no console errors', errors.length === 0);
  if (errors.length) console.log(errors);
} finally {
  await browser.close();
}
console.log(`${passed} passed, ${failed} failed`);
process.exit(failed ? 1 : 0);
