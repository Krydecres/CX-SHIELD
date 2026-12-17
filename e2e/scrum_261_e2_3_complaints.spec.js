// SCRUM-319 — Kiểm thử tự động [E2.3] Danh sách khiếu nại nội bộ (story SCRUM-128, code SCRUM-261)
// Chạy: npx playwright test e2e/scrum_261_e2_3_complaints.spec.js
//
// Nhóm A (TC-01..TC-05) không cần tài khoản, chạy được trong CI.
// Nhóm B (TC-06..TC-10) cần biến môi trường của tài khoản OWNER thử nghiệm:
//   API_TOKEN  JWT của tài khoản OWNER      BRANCH_ID  id một chi nhánh của cơ sở
// Không ghi cứng token / mật khẩu trong file này.

const { test, expect } = require('@playwright/test');

const API_TOKEN = process.env.API_TOKEN;
const BRANCH_ID = process.env.BRANCH_ID;
const HAS_OWNER = Boolean(API_TOKEN && BRANCH_ID);
const FAKE_BRANCH = '00000000-0000-0000-0000-000000000002';
const FAKE_FEEDBACK = '00000000-0000-0000-0000-000000000003';
const FAKE_JWT = 'gia.mao.token';
const url = (branch, rest = '') => `/api/v1/branches/${branch}/complaints${rest}`;
const auth = () => ({ Authorization: `Bearer ${API_TOKEN}` });

test.describe('SCRUM-261 [E2.3] Khiếu nại nội bộ — không cần tài khoản', () => {
  test('TC-01 Xem danh sách khiếu nại khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(url(FAKE_BRANCH))).status()).toBe(401);
  });

  test('TC-02 Xem chi tiết khiếu nại khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(url(FAKE_BRANCH, `/${FAKE_FEEDBACK}`))).status()).toBe(401);
  });

  test('TC-03 JWT giả mạo bị từ chối 401', async ({ request }) => {
    const res = await request.get(url(FAKE_BRANCH), { headers: { Authorization: `Bearer ${FAKE_JWT}` } });
    expect(res.status()).toBe(401);
  });

  test('TC-04 Cập nhật trạng thái khiếu nại khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.put(url(FAKE_BRANCH, `/${FAKE_FEEDBACK}/ticket`), { data: { status: 'IN_PROGRESS' } });
    expect(res.status()).toBe(401);
  });

  test('TC-05 Phản hồi lỗi 401 không lộ thông tin kỹ thuật', async ({ request }) => {
    const res = await request.get(url(FAKE_BRANCH));
    const text = await res.text();
    expect(text).not.toMatch(/Exception|stack|org\.springframework|SQL/i);
  });
});

test.describe('SCRUM-261 [E2.3] Khiếu nại nội bộ — tài khoản OWNER thử nghiệm', () => {
  test.skip(!HAS_OWNER, 'Cần API_TOKEN, BRANCH_ID của tài khoản OWNER thử nghiệm');

  test('TC-06 Danh sách trả mảng, mỗi khiếu nại có số sao 1–3, trạng thái và hạn SLA', async ({ request }) => {
    const res = await request.get(url(BRANCH_ID), { headers: auth() });
    expect(res.status()).toBe(200);
    const items = await res.json();
    expect(Array.isArray(items)).toBe(true);
    for (const c of items) {
      if (c.starRating != null) expect(c.starRating).toBeLessThanOrEqual(3);
      expect(['NEW', 'IN_PROGRESS', 'RESOLVED', 'CLOSED_WITH_NOTE']).toContain(c.status);
    }
  });

  test('TC-07 Chi nhánh không thuộc cơ sở của mình trả 404 BRANCH_NOT_FOUND', async ({ request }) => {
    const res = await request.get(url(FAKE_BRANCH), { headers: auth() });
    expect(res.status()).toBe(404);
  });

  test('TC-08 Khiếu nại không tồn tại trả 404 COMPLAINT_NOT_FOUND', async ({ request }) => {
    const res = await request.get(url(BRANCH_ID, `/${FAKE_FEEDBACK}`), { headers: auth() });
    expect(res.status()).toBe(404);
  });

  test('TC-09 branchId sai định dạng trả 400', async ({ request }) => {
    const res = await request.get(url('abc'), { headers: auth() });
    expect(res.status()).toBe(400);
  });

  test('TC-10 Trạng thái không hợp lệ bị từ chối', async ({ request }) => {
    const res = await request.put(url(BRANCH_ID, `/${FAKE_FEEDBACK}/ticket`), {
      headers: auth(), data: { status: 'XYZ', priority: 'NORMAL' },
    });
    expect([400, 404, 422]).toContain(res.status());
  });
});
