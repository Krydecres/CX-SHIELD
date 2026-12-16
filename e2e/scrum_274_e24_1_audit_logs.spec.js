// SCRUM-358 — Kiểm thử tự động [E24.1] Nhật ký thao tác hệ thống (story SCRUM-178, task code SCRUM-274, màn D5-14)
// Chạy: npx playwright test e2e/scrum_274_e24_1_audit_logs.spec.js
//
// Nhóm A không cần tài khoản (CI). Nhóm B: OWNER_TOKEN, BM_TOKEN, CS_TOKEN, BUSINESS_ID, BRANCH_ID (của BM)

const { test, expect } = require('@playwright/test');

const { OWNER_TOKEN, BM_TOKEN, CS_TOKEN, BUSINESS_ID, BRANCH_ID } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const logs = (biz) => `/api/v1/businesses/${biz}/audit-logs`;

test.describe('SCRUM-274 [E24.1] Nhật ký — không cần tài khoản', () => {
  test('TC-01 Xem nhật ký khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(logs(FAKE))).status()).toBe(401);
  });

  test('TC-02 Xuất Excel khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(`${logs(FAKE)}/export`)).status()).toBe(401);
  });
});

test.describe('SCRUM-274 [E24.1] Nhật ký — có tài khoản', () => {
  test.skip(!OWNER_TOKEN || !BUSINESS_ID, 'Cần OWNER_TOKEN và BUSINESS_ID');

  test('TC-03 Chủ cơ sở thấy nhật ký tạo/sửa chi nhánh và nhân sự', async ({ request }) => {
    // Cần migration database/n5_e24_1_audit_logs.sql (SCRUM-617, đã áp dụng lên CSDL nhóm 16/12/2026).
    const body = await (await request.get(logs(BUSINESS_ID), { headers: bearer(OWNER_TOKEN) })).json();
    const types = body.items.map((i) => i.objectType);
    expect(types).toEqual(expect.arrayContaining(['BRANCH', 'MEMBERSHIP']));
  });

  test('TC-04 Khoảng thời gian ngược (from > to) trả 400 INVALID_DATE_RANGE', async ({ request }) => {
    const res = await request.get(`${logs(BUSINESS_ID)}?from=2026-12-31T00:00:00Z&to=2026-01-01T00:00:00Z`, {
      headers: bearer(OWNER_TOKEN),
    });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('INVALID_DATE_RANGE');
  });

  test('TC-05 Xuất Excel trả file .xlsx', async ({ request }) => {
    test.fail(true, 'SCRUM-627 — export truyền size 5000 nên bị INVALID_PAGE_SIZE');
    const res = await request.get(`${logs(BUSINESS_ID)}/export`, { headers: bearer(OWNER_TOKEN) });
    expect(res.status()).toBe(200);
    expect(res.headers()['content-type']).toContain('spreadsheetml');
  });

  test('TC-06 Quản lý chi nhánh chỉ thấy nhật ký có branch_id thuộc chi nhánh của mình', async ({ request }) => {
    test.skip(!BM_TOKEN || !BRANCH_ID, 'Cần BM_TOKEN và BRANCH_ID');
    const body = await (await request.get(logs(BUSINESS_ID), { headers: bearer(BM_TOKEN) })).json();
    for (const item of body.items) expect(item.branchId).toBe(BRANCH_ID);
  });

  test('TC-07 Thu ngân không được xem nhật ký (403)', async ({ request }) => {
    test.skip(!CS_TOKEN, 'Cần CS_TOKEN');
    expect((await request.get(logs(BUSINESS_ID), { headers: bearer(CS_TOKEN) })).status()).toBe(403);
  });
});
