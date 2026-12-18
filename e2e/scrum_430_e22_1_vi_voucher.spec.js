const { test, expect } = require('@playwright/test');

const BASE_URL = process.env.BASE_URL || 'http://localhost:3000';
const API_URL = process.env.API_URL || 'http://localhost:8080';
const EMAIL = process.env.TEST_EMAIL;
const PASS = process.env.TEST_PASS;
let token;

const validParams = new URLSearchParams({
  voucherCode: process.env.VOUCHER_CODE || 'CX-TEST-2026',
  name: 'Quà tặng khảo sát',
  type: 'AMOUNT',
  value: '50000',
  rewardId: process.env.REWARD_ID || 'test-reward',
  expiresAt: process.env.VOUCHER_EXPIRES_AT || new Date(Date.now() + 86400000).toISOString(),
  conditions: 'Chi tiêu >= 100k',
});
const expiredParams = new URLSearchParams(validParams);
expiredParams.set('expiresAt', new Date(Date.now() - 86400000).toISOString());

const url = (params) => `${BASE_URL}/#/voucher?${params.toString()}`;

async function login(request) {
  const res = await request.post(`${API_URL}/api/v1/public/auth/login`, {
    data: { email: EMAIL, password: PASS },
  });
  expect(res.status()).toBe(200);
  const body = await res.json();
  token = body.accessToken;
  expect(token).toBeTruthy();
}

async function injectAuth(page) {
  test.skip(!token, 'Cần TEST_EMAIL/TEST_PASS để đăng nhập');
  await page.addInitScript(({ k, v }) => localStorage.setItem(k, v), {
    k: 'flutter.cxshield.backend_auth',
    v: JSON.stringify(JSON.stringify({ accessToken: token })),
  });
}

async function openVoucher(page, params) {
  await injectAuth(page);
  const res = await page.goto(url(params), { waitUntil: 'domcontentloaded', timeout: 120000 });
  expect(res.status()).toBe(200);
  await page.waitForSelector('canvas', { state: 'attached', timeout: 120000 });
  await page.waitForTimeout(5000);
  expect(await page.locator('canvas').count()).toBeGreaterThan(0);
}

test.describe('SCRUM-430 (qa-auto) M2-05 E22.1 — voucher automation', () => {
  test.setTimeout(180000);
  test.beforeAll(async ({ request }) => {
    const res = await request.get(BASE_URL, { timeout: 5000 }).catch(() => null);
    test.skip(!res || res.status() >= 400, 'Frontend chưa chạy (CI không phục vụ frontend)');
    if (EMAIL && PASS) await login(request);
  });

  test('TC-01: Smoke mở M2-05', async ({ page }) => {
    await injectAuth(page);
    const res = await page.goto(`${BASE_URL}/#/voucher`, { waitUntil: 'domcontentloaded', timeout: 120000 });
    expect(res.status()).toBe(200);
    await page.waitForSelector('canvas', { state: 'attached', timeout: 120000 });
    await page.waitForTimeout(3000);
  });

  test('TC-02: Voucher còn hạn render', async ({ page }) => {
    await openVoucher(page, validParams);
    await page.screenshot({ path: 'testing/SCRUM-430/evidence/TC-02-valid.png', fullPage: true });
  });

  test('TC-04: Voucher không tìm thấy', async ({ page }) => {
    await injectAuth(page);
    const res = await page.goto(`${BASE_URL}/#/voucher`, { waitUntil: 'domcontentloaded', timeout: 120000 });
    expect(res.status()).toBe(200);
    await page.waitForSelector('canvas', { state: 'attached', timeout: 120000 });
    await page.waitForTimeout(5000);
    await page.screenshot({ path: 'testing/SCRUM-430/evidence/TC-04-not-found.png', fullPage: true });
  });

  test('TC-05: Voucher hết hạn render', async ({ page }) => {
    await openVoucher(page, expiredParams);
    await page.screenshot({ path: 'testing/SCRUM-430/evidence/TC-05-expired.png', fullPage: true });
  });

  test('TC-07: Hồi quy — reload giữ voucher', async ({ page }) => {
    await openVoucher(page, validParams);
    await page.reload({ waitUntil: 'domcontentloaded', timeout: 120000 });
    await page.waitForTimeout(30000);
    expect(page.url()).toContain('voucherCode');
    await page.screenshot({ path: 'testing/SCRUM-430/evidence/TC-07-reload.png', fullPage: true });
  });

  test('TC-03: Lịch sử khảo sát (không có API/UI trên màn này)', async ({ page }) => {
    test.skip(true, 'Màn M2-02 không có UI lịch sử khảo sát; /api/v1/customers/survey-history không tồn tại (404)');
  });

  test('TC-06: Dữ liệu khớp Supabase (bỏ qua, cần DB mẫu)', async ({ page }) => {
    test.skip(true, 'Cần dữ liệu mẫu Supabase để đối chiếu');
  });
});