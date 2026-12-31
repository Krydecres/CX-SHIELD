const { test, expect } = require('@playwright/test');

const API_URL = process.env.API_URL || 'http://localhost:8080';
const BASE_URL = process.env.BASE_URL || 'http://localhost:3000';
const EMAIL = process.env.TEST_EMAIL;
const PASS = process.env.TEST_PASS;
const BRANCH_ID = process.env.BRANCH_ID || 'eb66fee8-f5fe-4c94-b0dd-931a05da6ba8';
const COMPLAINT_ID = process.env.COMPLAINT_ID || '';
const COMPENSATION_VOUCHER_ID = process.env.COMPENSATION_VOUCHER_ID || '';
const BASE = `${API_URL}/api/v1/branches/${BRANCH_ID}/complaints`;

let token;

function authHeaders() {
  test.skip(!EMAIL || !PASS, 'Cần TEST_EMAIL/TEST_PASS');
  return { Authorization: `Bearer ${token}` };
}

async function login(request) {
  const res = await request.post(`${API_URL}/api/v1/public/auth/login`, {
    data: { email: EMAIL, password: PASS },
  });
  expect(res.status()).toBe(200);
  token = (await res.json()).accessToken;
  expect(token).toBeTruthy();
}

async function injectAuth(page) {
  test.skip(!token, 'Cần TEST_EMAIL/TEST_PASS để đăng nhập');
  await page.addInitScript(({ k, v }) => localStorage.setItem(k, v), {
    k: 'flutter.cxshield.backend_auth',
    v: JSON.stringify(JSON.stringify({ accessToken: token })),
  });
}

test.describe('SCRUM-436 (qa-auto) E31.1 — tự động gửi voucher đền bù', () => {
  test.beforeAll(async ({ request }) => {
    if (!EMAIL || !PASS) test.skip(true, 'Cần TEST_EMAIL/TEST_PASS');
    await login(request);
  });

  test('TC-01: Danh sách khiếu nại (nguồn dữ liệu đền bù) trả 200', async ({ request }) => {
    const res = await request.get(BASE, { headers: authHeaders() });
    expect(res.status()).toBe(200);
    expect(Array.isArray(await res.json())).toBe(true);
  });

  test('TC-02: Chi tiết khiếu nại trả 200', async ({ request }) => {
    const list = await (await request.get(BASE, { headers: authHeaders() })).json();
    test.skip(list.length === 0, 'Chưa có khiếu nại trong chi nhánh');
    const id = process.env.COMPLAINT_ID || list[0].id;
    const res = await request.get(`${BASE}/${id}`, { headers: authHeaders() });
    expect(res.status()).toBe(200);
    expect((await res.json()).id).toBe(id);
  });

  test('TC-03: Gán voucher đền bù cho ticket (chỉ khi có voucher và RUN_WRITE_TESTS=true)', async ({ request }) => {
    test.skip(process.env.RUN_WRITE_TESTS !== 'true', 'Write test bật bằng RUN_WRITE_TESTS=true');
    test.skip(!COMPLAINT_ID || !COMPENSATION_VOUCHER_ID, 'Cần COMPLAINT_ID và COMPENSATION_VOUCHER_ID');
    const res = await request.put(`${BASE}/${COMPLAINT_ID}/ticket`, {
      headers: { ...authHeaders(), 'Content-Type': 'application/json' },
      data: { status: 'RESOLVED', compensationVoucherId: COMPENSATION_VOUCHER_ID, note: 'Kiem thu SCRUM-436' },
    });
    expect([200, 204]).toContain(res.status());
    const detail = await (await request.get(`${BASE}/${COMPLAINT_ID}`, { headers: authHeaders() })).json();
    expect(detail.ticket?.compensationVoucherId ?? detail.ticket?.compensation_voucher_id).toBe(COMPENSATION_VOUCHER_ID);
  });

  test('TC-04: compensationVoucherId không hợp lệ trả 400/404', async ({ request }) => {
    test.skip(process.env.RUN_WRITE_TESTS !== 'true', 'Write test bật bằng RUN_WRITE_TESTS=true');
    test.skip(!COMPLAINT_ID, 'Cần COMPLAINT_ID');
    const res = await request.put(`${BASE}/${COMPLAINT_ID}/ticket`, {
      headers: { ...authHeaders(), 'Content-Type': 'application/json' },
      data: { status: 'IN_PROGRESS', compensationVoucherId: 'not-a-uuid' },
    });
    expect([400, 404, 422]).toContain(res.status());
  });

  test('TC-05: Màn khiếu nại render (chỉ khi RUN_UI_TESTS=true)', async ({ page }) => {
    test.skip(process.env.RUN_UI_TESTS !== 'true', 'UI test bật bằng RUN_UI_TESTS=true');
    test.setTimeout(180000);
    await injectAuth(page);
    const res = await page.goto(`${BASE_URL}/#/complaints`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    expect(res.status()).toBe(200);
    await page.waitForSelector('canvas', { state: 'attached', timeout: 120000 });
    await page.waitForTimeout(5000);
    expect(await page.locator('canvas').count()).toBeGreaterThan(0);
  });
});