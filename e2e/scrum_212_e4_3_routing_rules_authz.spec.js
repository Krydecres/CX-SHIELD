// SCRUM-629 — Hồi quy phân quyền [E4.3] quy tắc phân luồng / từ khóa phễu (story SCRUM-133, task code SCRUM-212)
// Phát hiện khi kiểm thử lại SCRUM-618 ngày 16/12/2026.
// Chạy: npx playwright test e2e/scrum_212_e4_3_routing_rules_authz.spec.js
//
// Nhóm A không cần tài khoản (CI). Nhóm B cần:
//   BUSINESS_ID   cơ sở THỬ
//   OUTSIDER_TOKEN tài khoản đã đăng ký nhưng KHÔNG thuộc BUSINESS_ID
//   CS_TOKEN      thu ngân của BUSINESS_ID

const { test, expect } = require('@playwright/test');

const { BUSINESS_ID, OUTSIDER_TOKEN, CS_TOKEN } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const rules = (id) => `/api/v1/businesses/${id}/routing-rules`;
const keywords = (id) => `/api/v1/businesses/${id}/keywords`;
const RULE = { satisfiedMinScore: 4, satisfiedMaxScore: 5, publicReviewEnabled: true };

test.describe('SCRUM-212 [E4.3] Phân quyền phễu — không cần tài khoản', () => {
  test('TC-01 Sửa quy tắc phân luồng khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.put(rules(FAKE), { data: RULE })).status()).toBe(401);
  });

  test('TC-02 Thêm từ khóa khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.post(keywords(FAKE), { data: { keyword: 'qa' } })).status()).toBe(401);
  });
});

test.describe('SCRUM-212 [E4.3] Phân quyền phễu — có tài khoản', () => {
  test.skip(!BUSINESS_ID, 'Cần BUSINESS_ID');

  test('TC-03 Người ngoài cơ sở không sửa được quy tắc phân luồng (403/404)', async ({ request }) => {
    test.skip(!OUTSIDER_TOKEN, 'Cần OUTSIDER_TOKEN');
    test.fail(true, 'SCRUM-629 — đang trả 200 và ghi đè cấu hình');
    const res = await request.put(rules(BUSINESS_ID), { headers: bearer(OUTSIDER_TOKEN), data: RULE });
    expect([403, 404]).toContain(res.status());
  });

  test('TC-04 Người ngoài cơ sở không đọc được từ khóa phễu (403/404)', async ({ request }) => {
    test.skip(!OUTSIDER_TOKEN, 'Cần OUTSIDER_TOKEN');
    test.fail(true, 'SCRUM-629 — đang trả 200');
    const res = await request.get(keywords(BUSINESS_ID), { headers: bearer(OUTSIDER_TOKEN) });
    expect([403, 404]).toContain(res.status());
  });

  test('TC-05 Thu ngân không sửa được quy tắc phân luồng (403)', async ({ request }) => {
    test.skip(!CS_TOKEN, 'Cần CS_TOKEN');
    test.fail(true, 'SCRUM-629 — đang trả 200');
    const res = await request.put(rules(BUSINESS_ID), { headers: bearer(CS_TOKEN), data: RULE });
    expect(res.status()).toBe(403);
  });
});
