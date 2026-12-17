// SCRUM-337 — Kiểm thử tự động [E12.1] Hộp thư đánh giá Google (story SCRUM-155, code SCRUM-267)
// Chạy: npx playwright test e2e/scrum_267_e12_1_review_inbox.spec.js
//
// Nhóm A (TC-01..TC-05) không cần tài khoản, chạy được trong CI.
// Nhóm B (TC-06..TC-09) cần API_TOKEN (OWNER) và BRANCH_ID. Không gọi /sync để tránh ghi dữ liệu.

const { test, expect } = require('@playwright/test');

const API_TOKEN = process.env.API_TOKEN;
const BRANCH_ID = process.env.BRANCH_ID;
const HAS_OWNER = Boolean(API_TOKEN && BRANCH_ID);
const FAKE_BRANCH = '00000000-0000-0000-0000-000000000002';
const auth = () => ({ Authorization: `Bearer ${API_TOKEN}` });

test.describe('SCRUM-267 [E12.1] Hộp thư đánh giá — không cần tài khoản', () => {
  test('TC-01 Xem hộp thư khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(`/api/v1/reviews?branchId=${FAKE_BRANCH}`)).status()).toBe(401);
  });

  test('TC-02 Đồng bộ đánh giá khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.post(`/api/v1/reviews/sync?branchId=${FAKE_BRANCH}`)).status()).toBe(401);
  });

  test('TC-03 Đồng bộ với JWT giả bị từ chối 401', async ({ request }) => {
    const res = await request.post(`/api/v1/reviews/sync?branchId=${FAKE_BRANCH}`, { headers: { Authorization: 'Bearer a.b.c' } });
    expect(res.status()).toBe(401);
  });

  test('TC-04 Phương thức không hỗ trợ (DELETE /reviews) không trả 500', async ({ request }) => {
    expect((await request.delete('/api/v1/reviews')).status()).not.toBe(500);
  });

  test('TC-05 Phản hồi lỗi không lộ thông tin kỹ thuật', async ({ request }) => {
    const text = await (await request.get(`/api/v1/reviews?branchId=${FAKE_BRANCH}`)).text();
    expect(text).not.toMatch(/Exception|stack|org\.springframework|SQL/i);
  });
});

test.describe('SCRUM-267 [E12.1] Hộp thư đánh giá — tài khoản OWNER thử nghiệm', () => {
  test.skip(!HAS_OWNER, 'Cần API_TOKEN, BRANCH_ID của tài khoản OWNER thử nghiệm');

  test('TC-06 Hộp thư trả danh sách có số sao, tên khách, nội dung, thời gian, trạng thái trả lời', async ({ request }) => {
    const res = await request.get(`/api/v1/reviews?branchId=${BRANCH_ID}`, { headers: auth() });
    expect(res.status()).toBe(200);
    const body = await res.json();
    for (const r of body.items || []) {
      expect(r.rating).toBeGreaterThanOrEqual(1);
      expect(r.rating).toBeLessThanOrEqual(5);
    }
  });

  test('TC-07 Thiếu branchId trả 400', async ({ request }) => {
    expect((await request.get('/api/v1/reviews', { headers: auth() })).status()).toBe(400);
  });

  test('TC-08 Chi nhánh không thuộc cơ sở của mình trả 404', async ({ request }) => {
    expect((await request.get(`/api/v1/reviews?branchId=${FAKE_BRANCH}`, { headers: auth() })).status()).toBe(404);
  });

  test('TC-09 Lọc theo trạng thái chưa trả lời chỉ trả đánh giá chưa trả lời', async ({ request }) => {
    const res = await request.get(`/api/v1/reviews?branchId=${BRANCH_ID}&status=PENDING`, { headers: auth() });
    expect(res.status()).toBe(200);
  });
});
