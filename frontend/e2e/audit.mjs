// Admin audit page against the full local stack (see README "End-to-end checks").
// Needs user-service started with ADMIN_EMAILS containing E2E_ADMIN_EMAIL, and audit-service with
// EVENTS_ENABLED=true. Creates one admin (if missing) and one throwaway user.
import { chromium } from '@playwright/test';

const BASE = process.env.E2E_BASE_URL ?? 'http://127.0.0.1:5173';
const ADMIN_EMAIL = process.env.E2E_ADMIN_EMAIL ?? 'auditroot@example.test';
const PASSWORD = 'Passw0rd!long-e2e';
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD ?? PASSWORD;
const tag = Math.random().toString(36).slice(2, 8);
let passed = 0;
let failed = 0;

function check(name, ok) {
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}`);
  ok ? passed++ : failed++;
}

async function api(request, method, path, token, data) {
  const res = await request.fetch(`${BASE}${path}`, {
    method, data, headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  const text = await res.text();
  return { status: res.status(), body: text ? JSON.parse(text) : {} };
}

async function account(request, email, username, password = PASSWORD) {
  let r = await api(request, 'POST', '/api/v1/auth/register', null, { email, username, password });
  if (r.status >= 400) r = await api(request, 'POST', '/api/v1/auth/login', null, { identifier: email, password });
  if (!r.body.data) throw new Error(`could not register or sign in as ${email} (${r.status})`);
  return r.body.data;
}

async function login(page, identifier, password = PASSWORD) {
  await page.goto(`${BASE}/login`);
  await page.fill('input[name=identifier]', identifier);
  await page.fill('input[name=password]', password);
  await page.click('button[type=submit]');
  await page.waitForURL(/\/documents/);
}

const browser = await chromium.launch();
try {
  const context = await browser.newContext();
  const request = context.request;
  const admin = await account(request, ADMIN_EMAIL, 'auditroot', ADMIN_PASSWORD);
  check('admin account has the ADMIN role', admin.user.role === 'ADMIN');
  const bob = await account(request, `bob_${tag}@example.test`, `bob_${tag}`);
  await api(request, 'POST', `/api/v1/admin/users/${bob.user.userId}/block`, admin.accessToken);
  await api(request, 'POST', `/api/v1/admin/users/${bob.user.userId}/unblock`, admin.accessToken);

  const page = await context.newPage();
  await login(page, ADMIN_EMAIL, ADMIN_PASSWORD);
  check('admins see the Audit link', await page.locator('[data-test=nav-audit]').isVisible());
  await page.click('[data-test=nav-audit]');
  await page.waitForSelector('[data-test=audit-events]');

  await page.fill('[data-test=audit-subject]', `bob_${tag}`);
  await Promise.all([
    page.waitForResponse((r) => r.url().includes('/api/v1/audit/events?userId=')),
    page.click('[data-test=audit-filters] button[type=submit]'),
  ]);
  await page.waitForSelector('[data-test=audit-events], .empty, [role=alert]');
  const line = page.locator('[data-test=audit-events] li[data-type="user.blocked"]');
  // The events reach audit-service through Kafka, so allow a few reloads.
  for (let i = 0; i < 10 && !(await line.count()); i++) {
    await page.waitForTimeout(1000);
    await Promise.all([page.waitForResponse((r) => r.url().includes('/api/v1/audit/events?')), page.reload()]);
    await page.waitForSelector('[data-test=audit-events], .empty, [role=alert]');
  }
  check('the block shows up, with names', (await line.first().innerText()).includes(`auditroot blocked bob_${tag}`));
  check('the unblock too', await page.locator('li[data-type="user.unblocked"]').count() === 1);
  check('only that user\'s events are listed', (await page.locator('[data-test=audit-events] li').allInnerTexts()).every((t) => t.includes(`bob_${tag}`)));
  check('filters are in the URL', page.url().includes(`userId=${bob.user.userId}`));
  check('no email on the page', !(await page.content()).includes('@example.test'));

  const other = await browser.newContext();
  const bobPage = await other.newPage();
  await login(bobPage, `bob_${tag}`);
  check('non-admins have no Audit link', !(await bobPage.locator('[data-test=nav-audit]').count()));
  await bobPage.goto(`${BASE}/admin/audit`);
  await bobPage.waitForURL(/\/documents/);
  check('non-admins are sent back to their documents', bobPage.url().endsWith('/documents'));
  const direct = await api(other.request, 'GET', '/api/v1/audit/events', bob.accessToken);
  check('and the API refuses them (403)', direct.status === 403);
} finally {
  await browser.close();
}
console.log(`${passed} passed, ${failed} failed`);
process.exit(failed ? 1 : 0);
