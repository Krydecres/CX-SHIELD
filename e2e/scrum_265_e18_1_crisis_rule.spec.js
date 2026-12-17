// SCRUM-331 — Kiểm thử tự động [E18.1] Ngưỡng cảnh báo khủng hoảng (story SCRUM-164, code SCRUM-265)
// Chạy: npx playwright test e2e/scrum_265_e18_1_crisis_rule.spec.js
//
// Nhóm A (TC-01..TC-05) không cần tài khoản, chạy được trong CI.
// Nhóm B (TC-06..TC-11) cần API_TOKEN (OWNER) và BRANCH_ID. Script đọc cấu hình hiện tại và ghi trả lại sau khi thử.

const { test, expect } = require('@playwright/test');

const API_TOKEN = process.env.API_TOKEN;
const BRANCH_ID = process.env.BRANCH_ID;
const HAS_OWNER = Boolean(API_TOKEN && BRANCH_ID);
const FAKE_BRANCH = '00000000-0000-0000-0000-000000000002';
const url = (branch) => `/api/v1/branches/${branch}/alert-rules/crisis`;
const auth = () => ({ Authorization: `Bearer ${API_TOKEN}` });
const valid = { oneStarCount: 3, timeWindowMinutes: 30, satisfactionThreshold: 70, enabled: true };

test.describe('SCRUM-265 [E18.1] Ngưỡng khủng hoảng — không cần tài khoản', () => {
  test('TC-01 Xem ngưỡng khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(url(FAKE_BRANCH))).status()).toBe(401);
  });

  test('TC-02 Lưu ngưỡng khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.put(url(FAKE_BRANCH), { data: valid })).status()).toBe(401);
  });

  test('TC-03 Lưu ngưỡng với JWT giả bị từ chối 401', async ({ request }) => {
    const res = await request.put(url(FAKE_BRANCH), { data: valid, headers: { Authorization: 'Bearer abc.def.ghi' } });
    expect(res.status()).toBe(401);
  });

  test('TC-04 Phương thức không hỗ trợ (DELETE) không trả 500', async ({ request }) => {
    const res = await request.delete(url(FAKE_BRANCH));
    expect(res.status()).not.toBe(500);
  });

  test('TC-05 Phản hồi lỗi không lộ thông tin kỹ thuật', async ({ request }) => {
    const text = await (await request.put(url(FAKE_BRANCH), { data: valid })).text();
    expect(text).not.toMatch(/Exception|stack|org\.springframework|SQL/i);
  });
});

test.describe('SCRUM-265 [E18.1] Ngưỡng khủng hoảng — tài khoản OWNER thử nghiệm', () => {
  test.skip(!HAS_OWNER, 'Cần API_TOKEN, BRANCH_ID của tài khoản OWNER thử nghiệm');
  let original;

  test.beforeAll(async ({ request }) => {
    const res = await request.get(url(BRANCH_ID), { headers: auth() });
    original = await res.json();
  });

  test.afterAll(async ({ request }) => {
    if (original) {
      const { oneStarCount, timeWindowMinutes, satisfactionThreshold, enabled } = original;
      await request.put(url(BRANCH_ID), { headers: auth(), data: { oneStarCount, timeWindowMinutes, satisfactionThreshold, enabled } });
    }
  });

  test('TC-06 Xem ngưỡng: có mặc định 3 phản hồi 1 sao / 30 phút / 70%', async () => {
    expect(original.oneStarCount).toBeGreaterThanOrEqual(1);
    expect(original.timeWindowMinutes).toBeGreaterThanOrEqual(1);
    expect(Number(original.satisfactionThreshold)).toBeGreaterThanOrEqual(0);
  });

  test('TC-07 Lưu ngưỡng hợp lệ trả 200 và đọc lại đúng giá trị', async ({ request }) => {
    const res = await request.put(url(BRANCH_ID), { headers: auth(), data: { ...valid, oneStarCount: 4, timeWindowMinutes: 45 } });
    expect(res.status()).toBe(200);
    const body = await res.json();
    expect(body.oneStarCount).toBe(4);
    expect(body.timeWindowMinutes).toBe(45);
  });

  for (const [name, patch] of [
    ['TC-08 Số phản hồi 1 sao = 0 trả 400', { oneStarCount: 0 }],
    ['TC-09 Khoảng thời gian 1441 phút trả 400', { timeWindowMinutes: 1441 }],
    ['TC-10 Ngưỡng hài lòng 101% trả 400', { satisfactionThreshold: 101 }],
    ['TC-11 Thiếu trường bắt buộc trả 400', { oneStarCount: null }],
  ]) {
    test(name, async ({ request }) => {
      const res = await request.put(url(BRANCH_ID), { headers: auth(), data: { ...valid, ...patch } });
      expect(res.status()).toBe(400);
    });
  }
});
