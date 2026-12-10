// SCRUM-536 — Kiểm thử tự động [E36.1] Quản trị cơ sở thuê bao
// (story SCRUM-478, task code SCRUM-494 — Hiếu Vũ Đức, màn D6-10)
// Chạy: npx playwright test e2e/scrum_494_e36_1_tenants.spec.js
//
// Nhóm A (TC-01..TC-05) không cần tài khoản, chạy được trong CI (backend profile smoke).
// Nhóm B cần backend nối Supabase nhóm và biến môi trường:
//   USER_TOKEN        JWT của một tài khoản KHÔNG phải PLATFORM_ADMIN (TC-06)
//   ADMIN_TOKEN       JWT của tài khoản PLATFORM_ADMIN (TC-07..TC-11)
//   TEST_BUSINESS_ID  (tuỳ chọn) cơ sở thử để tạm khoá rồi mở lại (TC-11). Không dùng cơ sở thật của khách.

const { test, expect } = require('@playwright/test');

const USER_TOKEN = process.env.USER_TOKEN;
const ADMIN_TOKEN = process.env.ADMIN_TOKEN;
const TEST_BUSINESS_ID = process.env.TEST_BUSINESS_ID;
const FAKE_BIZ = '00000000-0000-0000-0000-000000000001';
const BASE = '/api/v1/platform/tenants';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });

test.describe('SCRUM-494 [E36.1] Cơ sở thuê bao — không cần tài khoản', () => {
  test('TC-01 Xem danh sách cơ sở khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(BASE)).status()).toBe(401);
  });

  test('TC-02 Xem thống kê khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(`${BASE}/stats`)).status()).toBe(401);
  });

  test('TC-03 Gia hạn khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.post(`${BASE}/${FAKE_BIZ}/extend`, { data: { days: 30 } })).status()).toBe(401);
  });

  test('TC-04 Tạm khoá khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.post(`${BASE}/${FAKE_BIZ}/suspend`, { data: { reason: 'qa' } })).status()).toBe(401);
  });

  test('TC-05 Mở lại với JWT giả bị từ chối 401', async ({ request }) => {
    const res = await request.post(`${BASE}/${FAKE_BIZ}/reactivate`, { headers: bearer('abc.def.ghi'), data: {} });
    expect(res.status()).toBe(401);
  });
});

test.describe('SCRUM-494 [E36.1] Cơ sở thuê bao — phân quyền', () => {
  test('TC-06 Tài khoản không phải PLATFORM_ADMIN bị chặn 403 PLATFORM_ADMIN_REQUIRED', async ({ request }) => {
    test.skip(!USER_TOKEN, 'Cần USER_TOKEN');
    const res = await request.get(BASE, { headers: bearer(USER_TOKEN) });
    expect(res.status()).toBe(403);
    expect((await res.json()).code).toBe('PLATFORM_ADMIN_REQUIRED');
  });
});

test.describe('SCRUM-494 [E36.1] Cơ sở thuê bao — PLATFORM_ADMIN', () => {
  test.skip(!ADMIN_TOKEN, 'Cần ADMIN_TOKEN của PLATFORM_ADMIN');

  test('TC-07 Danh sách trả hạn mức chi nhánh / QR và trạng thái của từng cơ sở', async ({ request }) => {
    const res = await request.get(BASE, { headers: bearer(ADMIN_TOKEN) });
    expect(res.status()).toBe(200);
    const list = (await res.json()).data;
    expect(list.length).toBeGreaterThan(0);
    for (const t of list) {
      expect(['ACTIVE', 'TRIAL', 'EXPIRING_SOON', 'EXPIRED', 'SUSPENDED', 'NO_PLAN']).toContain(t.state);
      expect(t.branchUsed).toBeGreaterThanOrEqual(0);
      expect(t.qrUsed).toBeGreaterThanOrEqual(0);
    }
  });

  test('TC-08 Tổng ở thống kê bằng số dòng danh sách và bằng tổng các trạng thái', async ({ request }) => {
    const list = (await (await request.get(BASE, { headers: bearer(ADMIN_TOKEN) })).json()).data;
    const stats = (await (await request.get(`${BASE}/stats`, { headers: bearer(ADMIN_TOKEN) })).json()).data;
    expect(stats.total).toBe(list.length);
    expect(Object.values(stats.byState).reduce((a, b) => a + b, 0)).toBe(stats.total);
  });

  test('TC-09 Gia hạn 0 ngày và 3651 ngày trả 400 INVALID_DAYS', async ({ request }) => {
    const list = (await (await request.get(BASE, { headers: bearer(ADMIN_TOKEN) })).json()).data;
    const withPlan = list.find((t) => t.state !== 'NO_PLAN');
    test.skip(!withPlan, 'Không có cơ sở nào có thuê bao');
    for (const days of [0, 3651]) {
      const res = await request.post(`${BASE}/${withPlan.businessId}/extend`, {
        headers: bearer(ADMIN_TOKEN),
        data: { days },
      });
      expect(res.status()).toBe(400);
      expect((await res.json()).code).toBe('INVALID_DAYS');
    }
  });

  test('TC-10 Thao tác với cơ sở không tồn tại trả 404 TENANT_NOT_FOUND', async ({ request }) => {
    const res = await request.post(`${BASE}/${FAKE_BIZ}/suspend`, { headers: bearer(ADMIN_TOKEN), data: { reason: 'qa' } });
    expect(res.status()).toBe(404);
    expect((await res.json()).code).toBe('TENANT_NOT_FOUND');
  });

  test('TC-11 Tạm khoá → khoá lần 2 bị 409 → mở lại → mở lần 2 bị 409', async ({ request }) => {
    test.skip(!TEST_BUSINESS_ID, 'Cần TEST_BUSINESS_ID');
    const url = (a) => `${BASE}/${TEST_BUSINESS_ID}/${a}`;
    const s1 = await request.post(url('suspend'), { headers: bearer(ADMIN_TOKEN), data: { reason: 'QA SCRUM-536 TC-11' } });
    expect(s1.status()).toBe(200);
    expect((await s1.json()).data.state).toBe('SUSPENDED');
    expect((await request.post(url('suspend'), { headers: bearer(ADMIN_TOKEN), data: {} })).status()).toBe(409);
    const r1 = await request.post(url('reactivate'), { headers: bearer(ADMIN_TOKEN), data: { reason: 'QA SCRUM-536 TC-11' } });
    expect(r1.status()).toBe(200);
    expect((await r1.json()).data.businessStatus).toBe('ACTIVE');
    expect((await request.post(url('reactivate'), { headers: bearer(ADMIN_TOKEN), data: {} })).status()).toBe(409);
  });
});
