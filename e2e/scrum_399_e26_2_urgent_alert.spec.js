const { test, expect } = require('@playwright/test');

const API_URL = process.env.API_URL || 'http://localhost:8080';
const BUSINESS_ID = process.env.BUSINESS_ID || 'fc271221-b125-4ee0-9931-4b77369ced94';
const BRANCH_ID = process.env.BRANCH_ID || 'eb66fee8-f5fe-4c94-b0dd-931a05da6ba8';
const BASE = `${API_URL}/api/v1/businesses/${BUSINESS_ID}/branches/${BRANCH_ID}/urgent-alerts`;
const EMAIL = process.env.TEST_EMAIL;
const PASS = process.env.TEST_PASS;
const RESPONSE_ID = process.env.RESPONSE_ID;
const STAFF_EMAIL = process.env.TEST_STAFF_EMAIL || `qa.cx.staff.${new Date().toISOString().slice(0, 10)}@example.test`;
const STAFF_PASS = process.env.TEST_STAFF_PASS || 'QaTest12345';
const STAFF_CODE = 'QA399';

let token;
let staffToken;
let originalSettings;

function headers() {
  return { Authorization: `Bearer ${token}` };
}

function fullPayload(overrides = {}) {
  return {
    enabled: true,
    phones: ['0901234567'],
    smsFlash: true,
    voiceCall: false,
    onUrgentCallback: true,
    onCrisis: true,
    smsConfigured: false,
    voiceConfigured: false,
    ...overrides,
  };
}

async function login(email, password) {
  const res = await requestPost(`${API_URL}/api/v1/public/auth/login`, { email, password });
  expect(res.status, `login ${email}`).toBe(200);
  return (await res.json()).accessToken;
}

async function requestPost(url, data) {
  const res = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  });
  return res;
}

async function putSettings(body) {
  return fetch(`${BASE}/settings`, {
    method: 'PUT',
    headers: { ...headers(), 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
}

async function getSettings() {
  const res = await fetch(`${BASE}/settings`, { headers: headers() });
  return res;
}

async function ensureStaff() {
  if (!EMAIL || !PASS) throw new Error('Cần TEST_EMAIL/TEST_PASS (tài khoản quản lý)');
  token = await login(EMAIL, PASS);
  const reg = await fetch(`${API_URL}/api/v1/public/auth/register`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: STAFF_EMAIL, password: STAFF_PASS, fullName: 'QA Staff 399' }),
  });
  if (reg.status === 409) {
    // Tài khoản đã tạo ở lần chạy trước.
  } else {
    expect(reg.status, `register staff ${STAFF_EMAIL}`).toBe(201);
  }
  staffToken = await login(STAFF_EMAIL, STAFF_PASS);
  const add = await fetch(`${API_URL}/api/v1/businesses/${BUSINESS_ID}/staff`, {
    method: 'POST',
    headers: { ...headers(), 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: STAFF_EMAIL, role: 'CS_STAFF', branchIds: [BRANCH_ID], staffCode: STAFF_CODE }),
  });
  expect([201, 409], `add staff ${STAFF_EMAIL}`).toContain(add.status);
  return staffToken;
}

test.describe('SCRUM-399 (qa-bb) X4-03 E26.2 — urgent alerts API black box', () => {
  test.beforeAll(async ({ request }, testInfo) => {
    if (!EMAIL || !PASS) {
      testInfo.skip(true, 'Cần TEST_EMAIL/TEST_PASS để đăng nhập');
      return;
    }
    token = await login(EMAIL, PASS);
    if (!token) {
      testInfo.skip(true, 'Đăng nhập OWNER thất bại');
      return;
    }
    const res = await getSettings();
    originalSettings = await res.json();
  });

  test.afterAll(async () => {
    if (!token || !originalSettings) return;
    await putSettings(fullPayload({
      enabled: originalSettings.enabled,
      phones: originalSettings.phones,
      smsFlash: originalSettings.smsFlash,
      voiceCall: originalSettings.voiceCall,
      onUrgentCallback: originalSettings.onUrgentCallback,
      onCrisis: originalSettings.onCrisis,
      smsConfigured: originalSettings.smsConfigured,
      voiceConfigured: originalSettings.voiceConfigured,
    }));
  });

  test('TC-01: GET settings và GET danh sách cảnh báo trả 200', async () => {
    const settings = await getSettings();
    expect(settings.status).toBe(200);
    const body = await settings.json();
    expect(body).toHaveProperty('enabled');
    expect(body).toHaveProperty('phones');

    const list = await fetch(`${BASE}?openOnly=true&days=7`, { headers: headers() });
    expect(list.status).toBe(200);
    expect(Array.isArray(await list.json())).toBe(true);
  });

  test('TC-02: PUT settings đủ 8 field -> 200 và đọc lại đúng (khôi phục sau)', async () => {
    const put = await putSettings(fullPayload());
    expect(put.status).toBe(200);
    const saved = await put.json();
    expect(saved.enabled).toBe(true);
    expect(saved.phones).toContain('0901234567');

    const read = await getSettings();
    expect(read.status).toBe(200);
    const body = await read.json();
    expect(body.enabled).toBe(true);
    expect(body.phones).toContain('0901234567');
  });

  test('TC-03: Body chỉ 6 field editable (thiếu smsConfigured/voiceConfigured) -> 200 (BUG-399-02: hiện 400)', async () => {
    const res = await fetch(`${BASE}/settings`, {
      method: 'PUT',
      headers: { ...headers(), 'Content-Type': 'application/json' },
      body: JSON.stringify({
        enabled: true,
        phones: ['0901234567'],
        smsFlash: true,
        voiceCall: false,
        onUrgentCallback: true,
        onCrisis: true,
      }),
    });
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body.enabled).toBe(true);
    expect(body.phones).toContain('0901234567');
  });

  test('TC-04: Gửi thử khi đã cấu hình -> 200 kèm kết quả SENT/FAILED', async () => {
    const enable = await putSettings(fullPayload());
    expect(enable.status).toBe(200);

    const res = await fetch(`${BASE}/settings/test`, { method: 'POST', headers: headers() });
    expect(res.status).toBe(200);
    const deliveries = await res.json();
    expect(Array.isArray(deliveries)).toBe(true);
    expect(deliveries.length).toBeGreaterThan(0);
    for (const d of deliveries) {
      expect(d).toHaveProperty('channel');
      expect(d).toHaveProperty('recipient');
      expect(d).toHaveProperty('sent');
      expect(d).toHaveProperty('error');
    }
    // Môi trường hiện chưa cấu hình SMS provider -> sent:false kèm error rõ ràng.
    const failed = deliveries.find((d) => d.sent === false);
    if (failed) expect(failed.error).toMatch(/SMS_API_URL|SMS_API_KEY|provider/i);
  });

  test('TC-05: Số điện thoại sai định dạng -> 400 URGENT_PHONE_INVALID', async () => {
    for (const phone of ['abc', '090123456', '09012345678']) {
      const res = await putSettings(fullPayload({ phones: [phone] }));
      expect(res.status, `phone ${phone}`).toBe(400);
      expect((await res.json()).code).toBe('URGENT_PHONE_INVALID');
    }
  });

  test('TC-06: Bỏ trống số điện thoại khi bật -> 400 URGENT_PHONE_REQUIRED', async () => {
    const res = await putSettings(fullPayload({ phones: [] }));
    expect(res.status).toBe(400);
    expect((await res.json()).code).toBe('URGENT_PHONE_REQUIRED');
  });

  test('TC-07: Không chọn kênh gửi -> 400 URGENT_CHANNEL_REQUIRED', async () => {
    const res = await putSettings(fullPayload({ smsFlash: false, voiceCall: false }));
    expect(res.status).toBe(400);
    expect((await res.json()).code).toBe('URGENT_CHANNEL_REQUIRED');
  });

  test('TC-08: 6 số -> 400 URGENT_PHONE_LIMIT; 5 số -> 200 (biên)', async () => {
    const six = await putSettings(fullPayload({
      phones: ['0901234567', '0901234568', '0901234569', '0901234570', '0901234571', '0901234572'],
    }));
    expect(six.status).toBe(400);
    expect((await six.json()).code).toBe('URGENT_PHONE_LIMIT');

    const five = await putSettings(fullPayload({
      phones: ['0901234567', '0901234568', '0901234569', '0901234570', '0901234571'],
    }));
    expect(five.status).toBe(200);
    expect((await five.json()).phones).toHaveLength(5);
  });

  test('TC-09: CS_STAFF không cấu hình được -> 403 DENIED', async () => {
    await ensureStaff();
    const res = await fetch(`${BASE}/settings`, {
      method: 'PUT',
      headers: { Authorization: `Bearer ${staffToken}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(fullPayload()),
    });
    expect(res.status).toBe(403);
    expect((await res.json()).message).toContain('Chỉ Chủ cơ sở hoặc Quản lý chi nhánh');
  });

  test('TC-10: Tạo góp ý urgent -> cảnh báo xuất hiện có gửi/thất bại', async () => {
    if (!RESPONSE_ID) test.skip(true, 'Cần RESPONSE_ID để tạo góp ý urgent');
    const body = {
      responseId: RESPONSE_ID,
      commentText: `QA urgent callback SCRUM-399 ${Date.now()}`,
      customerPhone: '0905050600',
      consentToContact: true,
      urgentCallback: true,
      topicIds: [],
    };
    const created = await fetch(`${API_URL}/api/v1/feedbacks`, {
      method: 'POST',
      headers: { ...headers(), 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    expect(created.status).toBe(200);
    const createdBody = await created.json();
    const feedbackId = createdBody.data?.feedbackId;
    expect(feedbackId).toBeTruthy();

    const list = await fetch(`${BASE}?openOnly=false&days=7`, { headers: headers() });
    expect(list.status).toBe(200);
    const alerts = await list.json();
    const alert = alerts.find((a) => a.feedbackId === feedbackId);
    expect(alert).toBeTruthy();
    expect(alert.sentCount + alert.failedCount).toBeGreaterThan(0);
    expect(alert.customerPhone).toBe('0905050600');
  });

  test('TC-11: ACK cảnh báo -> 204 (BUG-399-01: hiện 502 UPSTREAM_ERROR)', async () => {
    if (!RESPONSE_ID) test.skip(true, 'Cần RESPONSE_ID để tạo góp ý urgent');
    const body = {
      responseId: RESPONSE_ID,
      commentText: `QA urgent ack SCRUM-399 ${Date.now()}`,
      customerPhone: '0905050600',
      consentToContact: true,
      urgentCallback: true,
      topicIds: [],
    };
    const created = await fetch(`${API_URL}/api/v1/feedbacks`, {
      method: 'POST',
      headers: { ...headers(), 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    expect(created.status).toBe(200);
    const feedbackId = (await created.json()).data.feedbackId;

    const ack = await fetch(`${BASE}/${feedbackId}/acknowledge`, {
      method: 'POST',
      headers: { ...headers(), 'Content-Type': 'application/json' },
      body: JSON.stringify({ note: 'QA da xu ly' }),
    });
    expect(ack.status).toBe(204);

    const list = await fetch(`${BASE}?openOnly=false&days=7`, { headers: headers() });
    const alerts = await list.json();
    const alert = alerts.find((a) => a.feedbackId === feedbackId);
    expect(alert).toBeTruthy();
    expect(alert.acknowledgedAt).toBeTruthy();
  });
});