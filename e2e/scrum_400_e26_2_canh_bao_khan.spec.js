const { test, expect } = require('@playwright/test');

const API_URL = process.env.API_URL || 'http://localhost:8080';
const BASE_URL = process.env.BASE_URL || 'http://localhost:3000';
const EMAIL = process.env.TEST_EMAIL;
const PASS = process.env.TEST_PASS;
const BUSINESS_ID = process.env.BUSINESS_ID || 'fc271221-b125-4ee0-9931-4b77369ced94';
const BRANCH_ID = process.env.BRANCH_ID || 'eb66fee8-f5fe-4c94-b0dd-931a05da6ba8';
const BASE = `${API_URL}/api/v1/businesses/${BUSINESS_ID}/branches/${BRANCH_ID}/urgent-alerts`;

let token;
let originalSettings;

function authHeaders() {
  test.skip(!EMAIL || !PASS, 'Cần TEST_EMAIL/TEST_PASS (không hardcode mật khẩu)');
  return { Authorization: `Bearer ${token}` };
}

async function login(request) {
  const res = await request.post(`${API_URL}/api/v1/public/auth/login`, {
    data: { email: EMAIL, password: PASS },
  });
  expect(res.status()).toBe(200);
  const body = await res.json();
  token = body.accessToken;
  expect(token).toBeTruthy();
}

test.describe('SCRUM-400 (qa-auto) X4-03 E26.2 — API automation', () => {
  test.beforeAll(async ({ request }) => {
    if (!EMAIL || !PASS) test.skip(true, 'Cần TEST_EMAIL/TEST_PASS');
    await login(request);
    const res = await request.get(`${BASE}/settings`, { headers: authHeaders() });
    if (res.ok()) originalSettings = await res.json();
  });

  test.afterAll(async ({ request }) => {
    if (!token || !originalSettings) return;
    await request.put(`${BASE}/settings`, {
      headers: { ...authHeaders(), 'Content-Type': 'application/json' },
      data: {
        enabled: originalSettings.enabled,
        phones: originalSettings.phones,
        smsFlash: originalSettings.smsFlash,
        voiceCall: originalSettings.voiceCall,
        onUrgentCallback: originalSettings.onUrgentCallback,
        onCrisis: originalSettings.onCrisis,
        smsConfigured: originalSettings.smsConfigured,
        voiceConfigured: originalSettings.voiceConfigured,
      },
    });
  });

  test('TC-01: Danh sách cảnh báo khẩn trả 200', async ({ request }) => {
    const res = await request.get(`${BASE}?openOnly=true&days=7`, { headers: authHeaders() });
    expect(res.status()).toBe(200);
    expect(Array.isArray(await res.json())).toBe(true);
  });

  test('TC-02: Lưu và đọc lại settings (đủ 8 field)', async ({ request }) => {
    const payload = {
      enabled: true, phones: ['0901234567'], smsFlash: true, voiceCall: false,
      onUrgentCallback: true, onCrisis: true, smsConfigured: false, voiceConfigured: false,
    };
    const put = await request.put(`${BASE}/settings`, {
      headers: { ...authHeaders(), 'Content-Type': 'application/json' }, data: payload,
    });
    expect(put.status()).toBe(200);
    const get = await request.get(`${BASE}/settings`, { headers: authHeaders() });
    expect(get.status()).toBe(200);
    const body = await get.json();
    expect(body.enabled).toBe(true);
    expect(body.phones).toContain('0901234567');
  });

  test('TC-03: Gửi thử cảnh báo trả 200', async ({ request }) => {
    const res = await request.post(`${BASE}/settings/test`, { headers: authHeaders() });
    expect(res.status()).toBe(200);
    const deliveries = await res.json();
    expect(Array.isArray(deliveries)).toBe(true);
    for (const d of deliveries) {
      expect(d).toHaveProperty('channel');
      expect(d).toHaveProperty('recipient');
      expect(d).toHaveProperty('sent');
    }
  });

  test('TC-05: Số điện thoại sai định dạng trả 400', async ({ request }) => {
    const res = await request.put(`${BASE}/settings`, {
      headers: { ...authHeaders(), 'Content-Type': 'application/json' },
      data: {
        enabled: true, phones: ['abc'], smsFlash: true, voiceCall: false,
        onUrgentCallback: true, onCrisis: true, smsConfigured: false, voiceConfigured: false,
      },
    });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('URGENT_PHONE_INVALID');
  });

  test('TC-07: Bỏ trống số điện thoại trả 400', async ({ request }) => {
    const res = await request.put(`${BASE}/settings`, {
      headers: { ...authHeaders(), 'Content-Type': 'application/json' },
      data: {
        enabled: true, phones: [], smsFlash: true, voiceCall: false,
        onUrgentCallback: true, onCrisis: true, smsConfigured: false, voiceConfigured: false,
      },
    });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('URGENT_PHONE_REQUIRED');
  });

  test('TC-08: Không chọn kênh trả 400', async ({ request }) => {
    const res = await request.put(`${BASE}/settings`, {
      headers: { ...authHeaders(), 'Content-Type': 'application/json' },
      data: {
        enabled: true, phones: ['0901234567'], smsFlash: false, voiceCall: false,
        onUrgentCallback: true, onCrisis: true, smsConfigured: false, voiceConfigured: false,
      },
    });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('URGENT_CHANNEL_REQUIRED');
  });

  test('TC-08b: Màn X4-03 render (chỉ khi RUN_UI_TESTS=true)', async ({ page }) => {
    test.skip(process.env.RUN_UI_TESTS !== 'true', 'UI test bật bằng RUN_UI_TESTS=true');
    test.skip(!token, 'Cần TEST_EMAIL/TEST_PASS để đăng nhập');
    test.setTimeout(150000);
    await page.addInitScript(({ k, v }) => localStorage.setItem(k, v), {
      k: 'flutter.cxshield.backend_auth',
      v: JSON.stringify(JSON.stringify({ accessToken: token })),
    });
    const res = await page.goto(`${BASE_URL}/#/alerts/urgent`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    expect(res.status()).toBe(200);
    await page.waitForSelector('canvas', { state: 'attached', timeout: 120000 });
    await page.waitForTimeout(5000);
    expect(await page.locator('canvas').count()).toBeGreaterThan(0);
  });
});