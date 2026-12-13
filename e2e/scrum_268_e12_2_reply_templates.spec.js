// SCRUM-340 — Kiểm thử tự động [E12.2] Trả lời đánh giá Google theo mẫu (story SCRUM-156, code SCRUM-268)
// Chạy: npx playwright test e2e/scrum_268_e12_2_reply_templates.spec.js
//
// Nhóm A (TC-01..TC-05) không cần tài khoản, chạy được trong CI.
// Nhóm B (TC-06..TC-10) cần API_TOKEN (OWNER) và BRANCH_ID. Mẫu thử do script tự tạo và tự xoá.

const { test, expect } = require('@playwright/test');

const API_TOKEN = process.env.API_TOKEN;
const BRANCH_ID = process.env.BRANCH_ID;
const HAS_OWNER = Boolean(API_TOKEN && BRANCH_ID);
const FAKE_BRANCH = '00000000-0000-0000-0000-000000000002';
const FAKE_ID = '00000000-0000-0000-0000-000000000009';
const auth = () => ({ Authorization: `Bearer ${API_TOKEN}` });
const q = (b) => `?branchId=${b}`;

test.describe('SCRUM-268 [E12.2] Mẫu trả lời — không cần tài khoản', () => {
  test('TC-01 Xem thư viện mẫu khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(`/api/v1/reviews/templates${q(FAKE_BRANCH)}`)).status()).toBe(401);
  });

  test('TC-02 Tạo mẫu khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.post(`/api/v1/reviews/templates${q(FAKE_BRANCH)}`, { data: { content: 'Cảm ơn' } })).status()).toBe(401);
  });

  test('TC-03 Trả lời đánh giá khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.post(`/api/v1/reviews/${FAKE_ID}/reply${q(FAKE_BRANCH)}`, { data: { content: 'Cảm ơn' } })).status()).toBe(401);
  });

  test('TC-04 Xoá mẫu khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.delete(`/api/v1/reviews/templates/${FAKE_ID}${q(FAKE_BRANCH)}`)).status()).toBe(401);
  });

  test('TC-05 Sửa mẫu với JWT giả bị từ chối 401', async ({ request }) => {
    const res = await request.put(`/api/v1/reviews/templates/${FAKE_ID}${q(FAKE_BRANCH)}`, {
      data: { content: 'x' }, headers: { Authorization: 'Bearer a.b.c' },
    });
    expect(res.status()).toBe(401);
  });
});

test.describe('SCRUM-268 [E12.2] Mẫu trả lời — tài khoản OWNER thử nghiệm', () => {
  test.skip(!HAS_OWNER, 'Cần API_TOKEN, BRANCH_ID của tài khoản OWNER thử nghiệm');

  test('TC-06 Tạo → sửa → xoá mẫu trả lời', async ({ request }) => {
    const created = await request.post(`/api/v1/reviews/templates${q(BRANCH_ID)}`, { headers: auth(), data: { content: 'QA mẫu thử E12.2' } });
    expect([200, 201]).toContain(created.status());
    const { id } = await created.json();
    const updated = await request.put(`/api/v1/reviews/templates/${id}${q(BRANCH_ID)}`, { headers: auth(), data: { content: 'QA mẫu thử E12.2 (sửa)' } });
    expect(updated.status()).toBe(200);
    const removed = await request.delete(`/api/v1/reviews/templates/${id}${q(BRANCH_ID)}`, { headers: auth() });
    expect([200, 204]).toContain(removed.status());
  });

  test('TC-07 Tạo mẫu nội dung rỗng trả 400 TEMPLATE_CONTENT_REQUIRED', async ({ request }) => {
    expect((await request.post(`/api/v1/reviews/templates${q(BRANCH_ID)}`, { headers: auth(), data: { content: '  ' } })).status()).toBe(400);
  });

  test('TC-08 Sửa mẫu không tồn tại trả 404 TEMPLATE_NOT_FOUND', async ({ request }) => {
    expect((await request.put(`/api/v1/reviews/templates/${FAKE_ID}${q(BRANCH_ID)}`, { headers: auth(), data: { content: 'x' } })).status()).toBe(404);
  });

  test('TC-09 Trả lời đánh giá không tồn tại trả 404 REVIEW_NOT_FOUND', async ({ request }) => {
    expect((await request.post(`/api/v1/reviews/${FAKE_ID}/reply${q(BRANCH_ID)}`, { headers: auth(), data: { content: 'Cảm ơn' } })).status()).toBe(404);
  });

  test('TC-10 Trả lời rỗng bị từ chối', async ({ request }) => {
    const res = await request.post(`/api/v1/reviews/${FAKE_ID}/reply${q(BRANCH_ID)}`, { headers: auth(), data: { content: '' } });
    expect([400, 404]).toContain(res.status());
  });
});
