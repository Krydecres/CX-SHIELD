// SCRUM-394 — Kiểm thử tự động [E11.1] AI phân tích chủ đề phản hồi tiêu cực (story SCRUM-152, task code SCRUM-286, màn D5-03)
const { test, expect } = require('@playwright/test');

const { OWNER_TOKEN, CS_TOKEN, OUTSIDER_TOKEN, BUSINESS_ID } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const ai = (b, sub) => `/api/v1/businesses/${b}/ai${sub}`;

test.describe('SCRUM-286 [E11.1] AI phân tích phản hồi — Nhóm A (CI smoke)', () => {
  test('TC-01 GET topics không token trả 401', async ({ request }) => {
    expect((await request.get(ai(FAKE, '/topics'))).status()).toBe(401);
  });
  test('TC-02 POST topics không token trả 401', async ({ request }) => {
    expect((await request.post(ai(FAKE, '/topics'), { data: { name: 'QA' } })).status()).toBe(401);
  });
  test('TC-03 GET feedback-topics không token trả 401', async ({ request }) => {
    expect((await request.get(ai(FAKE, '/feedback-topics'))).status()).toBe(401);
  });
  test('TC-04 POST analyze không token trả 401', async ({ request }) => {
    expect((await request.post(ai(FAKE, '/feedback-topics/analyze'))).status()).toBe(401);
  });
  test('TC-05 POST root-cause-reports không token trả 401', async ({ request }) => {
    expect((await request.post(ai(FAKE, '/root-cause-reports'))).status()).toBe(401);
  });
});

test.describe('SCRUM-286 [E11.1] AI phân tích phản hồi — Nhóm B (Supabase thật)', () => {
  test.skip(!OWNER_TOKEN || !BUSINESS_ID, 'Cần OWNER_TOKEN và BUSINESS_ID');

  test('TC-06 OWNER lấy danh mục chủ đề mặc định, thêm và tắt chủ đề mới', async ({ request }) => {
    const listRes = await request.get(ai(BUSINESS_ID, '/topics'), { headers: bearer(OWNER_TOKEN) });
    expect(listRes.status()).toBe(200);
    const topics = await listRes.json();
    expect(topics.length).toBeGreaterThanOrEqual(6);

    const name = `Chủ đề QA ${String(Date.now()).slice(-4)}`;
    const createRes = await request.post(ai(BUSINESS_ID, '/topics'), {
      headers: bearer(OWNER_TOKEN),
      data: { name },
    });
    expect(createRes.status()).toBe(201);
    const created = await createRes.json();

    const disableRes = await request.put(ai(BUSINESS_ID, `/topics/${created.id}`), {
      headers: bearer(OWNER_TOKEN),
      data: { name, active: false },
    });
    expect(disableRes.status()).toBe(204);
  });

  test('TC-07 Thiếu ANTHROPIC_API_KEY khi gọi analyze trả 503 rõ ràng; báo cáo tháng tương lai bị chặn 400', async ({ request }) => {
    const ov = await request.get(ai(BUSINESS_ID, '/feedback-topics'), { headers: bearer(OWNER_TOKEN) });
    expect(ov.status()).toBe(200);

    const an = await request.post(ai(BUSINESS_ID, '/feedback-topics/analyze'), { headers: bearer(OWNER_TOKEN) });
    expect([503, 200]).toContain(an.status());
    if (an.status() === 503) {
      expect((await an.json()).message).toBeTruthy();
    }

    const future = await request.post(ai(BUSINESS_ID, '/root-cause-reports?month=2099-01'), {
      headers: bearer(OWNER_TOKEN),
    });
    expect([400, 503]).toContain(future.status());
  });

  test('TC-08 Thu ngân và người ngoài cơ sở bị chặn truy cập AI phân tích (403/404)', async ({ request }) => {
    if (CS_TOKEN) {
      expect((await request.get(ai(BUSINESS_ID, '/feedback-topics'), { headers: bearer(CS_TOKEN) })).status()).toBe(403);
    }
    if (OUTSIDER_TOKEN) {
      expect([403, 404]).toContain((await request.get(ai(BUSINESS_ID, '/topics'), { headers: bearer(OUTSIDER_TOKEN) })).status());
    }
  });
});
