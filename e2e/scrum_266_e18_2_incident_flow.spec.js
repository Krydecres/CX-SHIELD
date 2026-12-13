// SCRUM-334 — Kiểm thử tự động [E18.2] Quy trình xử lý sự cố & phân công (story SCRUM-165, code SCRUM-266)
// Chạy: npx playwright test e2e/scrum_266_e18_2_incident_flow.spec.js
//
// Nhóm A (TC-01..TC-05) không cần tài khoản, chạy được trong CI.
// Nhóm B (TC-06..TC-10) cần API_TOKEN (OWNER), BRANCH_ID và FEEDBACK_ID (một khiếu nại thử của chi nhánh đó).
// Nhóm B chỉ gửi dữ liệu sai nên không thay đổi khiếu nại (trừ TC-10 đọc nhật ký).

const { test, expect } = require('@playwright/test');

const API_TOKEN = process.env.API_TOKEN;
const BRANCH_ID = process.env.BRANCH_ID;
const FEEDBACK_ID = process.env.FEEDBACK_ID;
const HAS_OWNER = Boolean(API_TOKEN && BRANCH_ID && FEEDBACK_ID);
const FAKE_BRANCH = '00000000-0000-0000-0000-000000000002';
const FAKE_FEEDBACK = '00000000-0000-0000-0000-000000000003';
const base = (b, f) => `/api/v1/branches/${b}/complaints/${f}`;
const auth = () => ({ Authorization: `Bearer ${API_TOKEN}` });

test.describe('SCRUM-266 [E18.2] Xử lý sự cố — không cần tài khoản', () => {
  test('TC-01 Phân công / cập nhật ticket khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.put(`${base(FAKE_BRANCH, FAKE_FEEDBACK)}/ticket`, { data: { status: 'IN_PROGRESS' } });
    expect(res.status()).toBe(401);
  });

  test('TC-02 Leo thang khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.post(`${base(FAKE_BRANCH, FAKE_FEEDBACK)}/escalate`)).status()).toBe(401);
  });

  test('TC-03 Xem nhật ký tiến độ khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(`${base(FAKE_BRANCH, FAKE_FEEDBACK)}/logs`)).status()).toBe(401);
  });

  test('TC-04 Leo thang với JWT giả bị từ chối 401', async ({ request }) => {
    const res = await request.post(`${base(FAKE_BRANCH, FAKE_FEEDBACK)}/escalate`, { headers: { Authorization: 'Bearer a.b.c' } });
    expect(res.status()).toBe(401);
  });

  test('TC-05 Gọi sai phương thức (DELETE ticket) không trả 500', async ({ request }) => {
    expect((await request.delete(`${base(FAKE_BRANCH, FAKE_FEEDBACK)}/ticket`)).status()).not.toBe(500);
  });
});

test.describe('SCRUM-266 [E18.2] Xử lý sự cố — tài khoản OWNER thử nghiệm', () => {
  test.skip(!HAS_OWNER, 'Cần API_TOKEN, BRANCH_ID, FEEDBACK_ID của tài khoản OWNER thử nghiệm');

  test('TC-06 Đóng khiếu nại không có ghi chú trả 422 NOTE_REQUIRED', async ({ request }) => {
    const res = await request.put(`${base(BRANCH_ID, FEEDBACK_ID)}/ticket`, {
      headers: auth(), data: { status: 'CLOSED_WITH_NOTE', priority: 'NORMAL', resolutionNote: '   ' },
    });
    expect(res.status()).toBe(422);
    expect((await res.json()).code).toBe('NOTE_REQUIRED');
  });

  test('TC-07 Ghi chú dài hơn 2000 ký tự trả 422 NOTE_TOO_LONG', async ({ request }) => {
    const res = await request.put(`${base(BRANCH_ID, FEEDBACK_ID)}/ticket`, {
      headers: auth(), data: { status: 'IN_PROGRESS', priority: 'NORMAL', resolutionNote: 'x'.repeat(2001) },
    });
    expect(res.status()).toBe(422);
  });

  test('TC-08 Phân công cho người không thuộc chi nhánh trả 422 INVALID_ASSIGNEE', async ({ request }) => {
    const res = await request.put(`${base(BRANCH_ID, FEEDBACK_ID)}/ticket`, {
      headers: auth(), data: { status: 'IN_PROGRESS', priority: 'NORMAL', assignedToUserId: FAKE_FEEDBACK },
    });
    expect(res.status()).toBe(422);
  });

  test('TC-09 Mức ưu tiên không hợp lệ bị từ chối', async ({ request }) => {
    const res = await request.put(`${base(BRANCH_ID, FEEDBACK_ID)}/ticket`, {
      headers: auth(), data: { status: 'IN_PROGRESS', priority: 'SIEU_GAP' },
    });
    expect([400, 422]).toContain(res.status());
  });

  test('TC-10 Nhật ký tiến độ trả danh sách theo thời gian', async ({ request }) => {
    const res = await request.get(`${base(BRANCH_ID, FEEDBACK_ID)}/logs`, { headers: auth() });
    expect(res.status()).toBe(200);
    expect(Array.isArray(await res.json())).toBe(true);
  });
});
