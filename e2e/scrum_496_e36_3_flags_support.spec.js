// SCRUM-542 — Kiểm thử tự động [E36.3] Truy cập hỗ trợ và cờ tính năng
// (story SCRUM-480, task code SCRUM-496 — Hiếu Vũ Đức, màn D6-12)
// Chạy: npx playwright test e2e/scrum_496_e36_3_flags_support.spec.js
//
// Nhóm A (TC-01..TC-05) không cần tài khoản, chạy được trong CI (backend profile smoke).
// Nhóm B cần backend nối Supabase nhóm và biến môi trường:
//   USER_TOKEN        JWT của tài khoản KHÔNG phải PLATFORM_ADMIN (TC-06, TC-07)
//   ADMIN_TOKEN       JWT của PLATFORM_ADMIN (TC-08..TC-12)
//   TEST_BUSINESS_ID  cơ sở thử để mở phiên hỗ trợ (TC-10..TC-12). Phiên mở ra sẽ được kết thúc ngay.

const { test, expect } = require('@playwright/test');

const USER_TOKEN = process.env.USER_TOKEN;
const ADMIN_TOKEN = process.env.ADMIN_TOKEN;
const TEST_BUSINESS_ID = process.env.TEST_BUSINESS_ID;
const FAKE_ID = '00000000-0000-0000-0000-000000000001';
const FLAGS = '/api/v1/platform/feature-flags';
const ACCESS = '/api/v1/platform/support-access';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });

test.describe('SCRUM-496 [E36.3] Cờ tính năng & phiên hỗ trợ — không cần tài khoản', () => {
  test('TC-01 Quản lý cờ tính năng khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(FLAGS)).status()).toBe(401);
  });

  test('TC-02 Tạo cờ tính năng khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.post(FLAGS, { data: { key: 'qa_flag' } })).status()).toBe(401);
  });

  test('TC-03 Cờ hiệu lực của cơ sở khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get('/api/v1/feature-flags')).status()).toBe(401);
  });

  test('TC-04 Mở phiên hỗ trợ khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.post(ACCESS, { data: { businessId: FAKE_ID, reason: 'qa test' } });
    expect(res.status()).toBe(401);
  });

  test('TC-05 Kết thúc phiên hỗ trợ với JWT giả bị từ chối 401', async ({ request }) => {
    expect((await request.post(`${ACCESS}/${FAKE_ID}/end`, { headers: bearer('abc.def.ghi') })).status()).toBe(401);
  });
});

test.describe('SCRUM-496 [E36.3] — tài khoản không phải PLATFORM_ADMIN', () => {
  test.skip(!USER_TOKEN, 'Cần USER_TOKEN');

  test('TC-06 Không xem / tạo được cờ tính năng: 403 PLATFORM_ADMIN_REQUIRED', async ({ request }) => {
    const res = await request.post(FLAGS, { headers: bearer(USER_TOKEN), data: { key: 'qa_should_fail' } });
    expect(res.status()).toBe(403);
    expect((await res.json()).code).toBe('PLATFORM_ADMIN_REQUIRED');
  });

  test('TC-07 Không mở được phiên hỗ trợ: 403, vẫn đọc được cờ hiệu lực của cơ sở mình', async ({ request }) => {
    expect((await request.get(ACCESS, { headers: bearer(USER_TOKEN) })).status()).toBe(403);
    const eff = await request.get('/api/v1/feature-flags', { headers: bearer(USER_TOKEN) });
    expect(eff.status()).toBe(200);
    expect(typeof (await eff.json()).data).toBe('object');
  });
});

test.describe('SCRUM-496 [E36.3] — PLATFORM_ADMIN', () => {
  test.skip(!ADMIN_TOKEN, 'Cần ADMIN_TOKEN của PLATFORM_ADMIN');
  test.describe.configure({ mode: 'serial' });

  test('TC-08 Khoá cờ sai định dạng (chữ hoa, dấu cách, 1 ký tự) trả 400 INVALID_FLAG_KEY', async ({ request }) => {
    for (const key of ['Bad Key', 'a', '9abc']) {
      const res = await request.post(FLAGS, { headers: bearer(ADMIN_TOKEN), data: { key } });
      expect(res.status()).toBe(400);
      expect((await res.json()).code).toBe('INVALID_FLAG_KEY');
    }
  });

  test('TC-09 Ghi đè phải nhắm đúng một đích: không có / có cả hai đều 400', async ({ request }) => {
    const flags = (await (await request.get(FLAGS, { headers: bearer(ADMIN_TOKEN) })).json()).data;
    test.skip(!flags.length, 'Chưa có cờ tính năng nào');
    const url = `${FLAGS}/${flags[0].id}/overrides`;
    const none = await request.post(url, { headers: bearer(ADMIN_TOKEN), data: { enabled: true } });
    expect(none.status()).toBe(400);
    expect((await none.json()).code).toBe('OVERRIDE_TARGET_REQUIRED');
    const both = await request.post(url, {
      headers: bearer(ADMIN_TOKEN),
      data: { enabled: true, businessId: FAKE_ID, planId: FAKE_ID },
    });
    expect(both.status()).toBe(400);
  });

  test('TC-10 Mở phiên hỗ trợ với lý do < 5 ký tự trả 400 REASON_REQUIRED', async ({ request }) => {
    test.skip(!TEST_BUSINESS_ID, 'Cần TEST_BUSINESS_ID');
    const res = await request.post(ACCESS, { headers: bearer(ADMIN_TOKEN), data: { businessId: TEST_BUSINESS_ID, reason: 'abc' } });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('REASON_REQUIRED');
  });

  test('TC-11 Mở phiên hỗ trợ cho cơ sở không tồn tại trả 404', async ({ request }) => {
    const res = await request.post(ACCESS, { headers: bearer(ADMIN_TOKEN), data: { businessId: FAKE_ID, reason: 'QA SCRUM-542' } });
    expect(res.status()).toBe(404);
  });

  test('TC-12 Mở phiên 5 phút → ACTIVE, có hạn → kết thúc sớm → ENDED', async ({ request }) => {
    test.skip(!TEST_BUSINESS_ID, 'Cần TEST_BUSINESS_ID');
    const open = await request.post(ACCESS, {
      headers: bearer(ADMIN_TOKEN),
      data: { businessId: TEST_BUSINESS_ID, reason: 'QA SCRUM-542 TC-12', minutes: 5 },
    });
    expect(open.status()).toBe(200);
    const grant = (await open.json()).data;
    expect(grant.state).toBe('ACTIVE');
    const minutes = (new Date(grant.expiresAt) - new Date(grant.grantedAt)) / 60000;
    expect(Math.round(minutes)).toBe(5);
    const end = await request.post(`${ACCESS}/${grant.id}/end`, { headers: bearer(ADMIN_TOKEN) });
    expect(end.status()).toBe(200);
    expect((await end.json()).data.state).toBe('ENDED');
  });
});
