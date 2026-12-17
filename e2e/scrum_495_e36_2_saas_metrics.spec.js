// SCRUM-539 — Kiểm thử tự động [E36.2] Chỉ số doanh thu SaaS (story SCRUM-479, task code SCRUM-495, màn D6-11)
// Chạy: npx playwright test e2e/scrum_495_e36_2_saas_metrics.spec.js
//
// Nhóm A không cần tài khoản (CI). Nhóm B:
//   USER_TOKEN   JWT của tài khoản KHÔNG phải PLATFORM_ADMIN
//   ADMIN_TOKEN  JWT của PLATFORM_ADMIN (máy kiểm thử cấp tạm qua CXSHIELD_PLATFORM_ADMIN_EMAILS)
//   TEST_BUSINESS_ID  cơ sở THỬ để gán kênh bán (không dùng cơ sở thật của khách)

const { test, expect } = require('@playwright/test');

const { USER_TOKEN, ADMIN_TOKEN, TEST_BUSINESS_ID } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const BASE = '/api/v1/platform/saas-metrics';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });

test.describe('SCRUM-495 [E36.2] Chỉ số SaaS — không cần tài khoản', () => {
  test('TC-01 Xem chỉ số khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(BASE)).status()).toBe(401);
  });

  test('TC-02 Xem kênh bán khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(`${BASE}/channels`)).status()).toBe(401);
  });

  test('TC-03 Gán kênh bán với JWT giả bị từ chối 401', async ({ request }) => {
    const res = await request.post(`${BASE}/channels/${FAKE}`, { headers: bearer('abc.def.ghi'), data: { channel: 'ONLINE' } });
    expect(res.status()).toBe(401);
  });
});

test.describe('SCRUM-495 [E36.2] Chỉ số SaaS — phân quyền', () => {
  test('TC-04 Tài khoản không phải PLATFORM_ADMIN bị chặn 403', async ({ request }) => {
    test.skip(!USER_TOKEN, 'Cần USER_TOKEN');
    const res = await request.get(BASE, { headers: bearer(USER_TOKEN) });
    expect(res.status()).toBe(403);
    expect((await res.json()).code).toBe('PLATFORM_ADMIN_REQUIRED');
  });
});

test.describe('SCRUM-495 [E36.2] Chỉ số SaaS — PLATFORM_ADMIN', () => {
  test.skip(!ADMIN_TOKEN, 'Cần ADMIN_TOKEN');

  for (const [input, expected] of [[1, 3], [6, 6], [24, 12]]) {
    test(`TC-05 months=${input} được kẹp về ${expected}`, async ({ request }) => {
      const body = await (await request.get(`${BASE}?months=${input}`, { headers: bearer(ADMIN_TOKEN) })).json();
      expect(body.data.months).toBe(expected);
    });
  }

  test('TC-06 Dữ liệu có đủ MRR, cơ sở mới, rời bỏ, ARPU, tách theo gói và kênh', async ({ request }) => {
    const { data } = await (await request.get(BASE, { headers: bearer(ADMIN_TOKEN) })).json();
    expect(data.summary).toEqual(expect.objectContaining({ mrr: expect.any(Number), arpu: expect.any(Number) }));
    expect(data).toHaveProperty('byPlan');
    expect(data).toHaveProperty('byChannel');
    expect(Object.keys(data.channelLabels)).toEqual(['DIRECT', 'ONLINE', 'PARTNER']);
  });

  test('TC-07 Kênh bán không hợp lệ trả 400 INVALID_CHANNEL; cơ sở không tồn tại trả 404', async ({ request }) => {
    const bad = await request.post(`${BASE}/channels/${TEST_BUSINESS_ID || FAKE}`, {
      headers: bearer(ADMIN_TOKEN), data: { channel: 'ZALO' },
    });
    expect(bad.status()).toBe(400);
    const missing = await request.post(`${BASE}/channels/${FAKE}`, { headers: bearer(ADMIN_TOKEN), data: { channel: 'ONLINE' } });
    expect(missing.status()).toBe(404);
  });

  test('TC-08 Gán kênh bán cho cơ sở thử được phản ánh trong danh sách kênh', async ({ request }) => {
    test.skip(!TEST_BUSINESS_ID, 'Cần TEST_BUSINESS_ID');
    const saved = await request.post(`${BASE}/channels/${TEST_BUSINESS_ID}`, {
      headers: bearer(ADMIN_TOKEN), data: { channel: 'PARTNER', note: 'e2e' },
    });
    expect(saved.status()).toBe(200);
    const list = (await (await request.get(`${BASE}/channels`, { headers: bearer(ADMIN_TOKEN) })).json()).data;
    expect(list.find((r) => r.businessId === TEST_BUSINESS_ID).channel).toBe('PARTNER');
  });
});
