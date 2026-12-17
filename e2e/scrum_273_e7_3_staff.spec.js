// SCRUM-355 — Kiểm thử tự động [E7.3] Phân quyền vai trò và nhân sự (story SCRUM-142, task code SCRUM-273, màn D3-04)
// Chạy: npx playwright test e2e/scrum_273_e7_3_staff.spec.js
//
// Nhóm A không cần tài khoản (CI). Nhóm B cần tài khoản thử (xem e2e/scrum_272_e7_2_branches.spec.js):
//   OWNER_TOKEN, BM_TOKEN, CS_TOKEN, BUSINESS_ID, BRANCH_ID, BRANCH2_ID
//   OWNER_MEMBERSHIP_ID  membership của Chủ cơ sở DUY NHẤT (ca chặn hạ quyền chủ cuối cùng)

const { test, expect } = require('@playwright/test');

const { OWNER_TOKEN, BM_TOKEN, CS_TOKEN, BUSINESS_ID, BRANCH2_ID, OWNER_MEMBERSHIP_ID } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const biz = (id) => `/api/v1/businesses/${id}`;

test.describe('SCRUM-273 [E7.3] Nhân sự — không cần tài khoản', () => {
  test('TC-01 Xem vai trò khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(`${biz(FAKE)}/roles`)).status()).toBe(401);
  });

  test('TC-02 Xem danh sách nhân sự khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(`${biz(FAKE)}/staff`)).status()).toBe(401);
  });

  test('TC-03 Thêm nhân sự khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.post(`${biz(FAKE)}/staff`, { data: { email: 'a@example.test', role: 'CASHIER' } });
    expect(res.status()).toBe(401);
  });

  test('TC-10 Gửi lời mời nhân sự khi chưa đăng nhập bị từ chối 401 (SCRUM-624)', async ({ request }) => {
    const res = await request.post(`${biz(FAKE)}/staff/invitations`, { data: { email: 'a@example.test', role: 'CASHIER' } });
    expect(res.status()).toBe(401);
  });
});

test.describe('SCRUM-273 [E7.3] Nhân sự — có tài khoản', () => {
  test.skip(!OWNER_TOKEN || !BUSINESS_ID, 'Cần OWNER_TOKEN và BUSINESS_ID');

  test('TC-04 Ma trận đủ 6 vai trò theo thứ tự cố định', async ({ request }) => {
    const roles = await (await request.get(`${biz(BUSINESS_ID)}/roles`, { headers: bearer(OWNER_TOKEN) })).json();
    expect(roles.map((r) => r.name)).toEqual(['OWNER', 'BRANCH_MANAGER', 'SHIFT_MANAGER', 'CS_STAFF', 'CASHIER', 'SERVER']);
  });

  test('TC-05 Thêm email chưa đăng ký trả 404 USER_NOT_FOUND', async ({ request }) => {
    const res = await request.post(`${biz(BUSINESS_ID)}/staff`, {
      headers: bearer(OWNER_TOKEN),
      data: { email: `chua.dang.ky.${Date.now()}@example.test`, role: 'CASHIER', branchIds: [BRANCH2_ID] },
    });
    expect(res.status()).toBe(404);
    expect((await res.json()).code).toBe('USER_NOT_FOUND');
  });

  test('TC-06 Vai trò không hợp lệ trả 400 INVALID_ROLE', async ({ request }) => {
    const res = await request.post(`${biz(BUSINESS_ID)}/staff`, {
      headers: bearer(OWNER_TOKEN), data: { email: 'x@example.test', role: 'ADMIN', branchIds: [BRANCH2_ID] },
    });
    expect(res.status()).toBe(400);
  });

  test('TC-07 Không hạ quyền / vô hiệu hoá Chủ cơ sở cuối cùng (409)', async ({ request }) => {
    test.skip(!OWNER_MEMBERSHIP_ID, 'Cần OWNER_MEMBERSHIP_ID');
    const res = await request.put(`${biz(BUSINESS_ID)}/staff/${OWNER_MEMBERSHIP_ID}`, {
      headers: bearer(OWNER_TOKEN), data: { role: 'OWNER', status: 'INACTIVE' },
    });
    expect(res.status()).toBe(409);
    expect((await res.json()).code).toBe('LAST_OWNER_REQUIRED');
  });

  test('TC-08 Quản lý chi nhánh xem được nhưng không thêm được nhân sự (403)', async ({ request }) => {
    test.skip(!BM_TOKEN, 'Cần BM_TOKEN');
    expect((await request.get(`${biz(BUSINESS_ID)}/staff`, { headers: bearer(BM_TOKEN) })).status()).toBe(200);
    const res = await request.post(`${biz(BUSINESS_ID)}/staff`, {
      headers: bearer(BM_TOKEN), data: { email: 'x@example.test', role: 'CASHIER', branchIds: [BRANCH2_ID] },
    });
    expect(res.status()).toBe(403);
  });

  test('TC-09 Thu ngân bị chặn cấu hình (thời gian gửi tin cảm ơn, nhật ký)', async ({ request }) => {
    test.skip(!CS_TOKEN, 'Cần CS_TOKEN (thu ngân đang ACTIVE)');
    const put = await request.put(`${biz(BUSINESS_ID)}/reward-settings`, {
      headers: bearer(CS_TOKEN), data: { thankYouDelayMinutes: 5 },
    });
    expect(put.status()).toBe(403);
    expect((await request.get(`${biz(BUSINESS_ID)}/audit-logs`, { headers: bearer(CS_TOKEN) })).status()).toBe(403);
  });

  test('TC-11 Email chưa đăng ký được tạo lời mời PENDING, mời lại không nhân bản, huỷ được (SCRUM-624)', async ({ request }) => {
    const email = `moi.qa.${Date.now()}@example.test`;
    const data = { email, role: 'CASHIER', branchIds: [BRANCH2_ID] };
    const first = await request.post(`${biz(BUSINESS_ID)}/staff/invitations`, { headers: bearer(OWNER_TOKEN), data });
    expect(first.status()).toBe(201);
    const inv = await first.json();
    expect(inv.status).toBe('PENDING');
    const again = await (await request.post(`${biz(BUSINESS_ID)}/staff/invitations`, {
      headers: bearer(OWNER_TOKEN), data: { ...data, email: email.toUpperCase() },
    })).json();
    expect(again.id).toBe(inv.id);
    const del = await request.delete(`${biz(BUSINESS_ID)}/staff-invitations/${inv.id}`, { headers: bearer(OWNER_TOKEN) });
    expect(del.status()).toBe(204);
  });

  test('TC-12 Quản lý chi nhánh không gửi được lời mời (403) (SCRUM-624)', async ({ request }) => {
    test.skip(!BM_TOKEN, 'Cần BM_TOKEN');
    const res = await request.post(`${biz(BUSINESS_ID)}/staff/invitations`, {
      headers: bearer(BM_TOKEN), data: { email: `bm.moi.${Date.now()}@example.test`, role: 'CASHIER', branchIds: [BRANCH2_ID] },
    });
    expect(res.status()).toBe(403);
  });
});
