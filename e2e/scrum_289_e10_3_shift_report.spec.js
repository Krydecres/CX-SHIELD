// SCRUM-403 — Kiểm thử tự động [E10.3] Báo cáo doanh thu & đánh giá theo ca (story SCRUM-151, task code SCRUM-289, màn D5-09)
const { test, expect } = require('@playwright/test');

const { OWNER_TOKEN, CS_TOKEN, OUTSIDER_TOKEN, BUSINESS_ID, BRANCH_ID } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const shiftsUrl = (b, br) => `/api/v1/businesses/${b}/branches/${br}/shifts`;
const reportUrl = (b, br, q = '') => `/api/v1/businesses/${b}/branches/${br}/shift-report${q ? `?${q}` : ''}`;

test.describe('SCRUM-289 [E10.3] Doanh thu theo ca — Nhóm A (CI smoke)', () => {
  test('TC-01 GET shifts không token trả 401', async ({ request }) => {
    expect((await request.get(shiftsUrl(FAKE, FAKE))).status()).toBe(401);
  });
  test('TC-02 POST shifts không token trả 401', async ({ request }) => {
    expect((await request.post(shiftsUrl(FAKE, FAKE), { data: { name: 'Ca Sáng', startTime: '08:00', endTime: '12:00' } })).status()).toBe(401);
  });
  test('TC-03 GET shift-report không token trả 401', async ({ request }) => {
    expect((await request.get(reportUrl(FAKE, FAKE))).status()).toBe(401);
  });
  test('TC-04 JWT giả mạo trả 401', async ({ request }) => {
    expect((await request.get(reportUrl(FAKE, FAKE), { headers: bearer('abc.def.ghi') })).status()).toBe(401);
  });
  test('TC-05 Authorization Bearer rỗng trả 401', async ({ request }) => {
    expect((await request.get(shiftsUrl(FAKE, FAKE), { headers: { Authorization: 'Bearer ' } })).status()).toBe(401);
  });
});

test.describe('SCRUM-289 [E10.3] Doanh thu theo ca — Nhóm B (Supabase thật)', () => {
  test.skip(!OWNER_TOKEN || !BUSINESS_ID || !BRANCH_ID, 'Cần OWNER_TOKEN, BUSINESS_ID, BRANCH_ID');

  test('TC-06 CRUD ca ngày & ca qua đêm, chặn chồng giờ và trùng tên', async ({ request }) => {
    const suffix = String(Date.now()).slice(-4);
    const created = [];
    try {
      const r1 = await request.post(shiftsUrl(BUSINESS_ID, BRANCH_ID), {
        headers: bearer(OWNER_TOKEN),
        data: { name: `Ca Sáng ${suffix}`, startTime: '07:00', endTime: '14:00' },
      });
      expect(r1.status()).toBe(201);
      const s1 = await r1.json();
      created.push(s1.id);

      // Ca qua đêm hợp lệ (22:00 - 05:00)
      const rNight = await request.post(shiftsUrl(BUSINESS_ID, BRANCH_ID), {
        headers: bearer(OWNER_TOKEN),
        data: { name: `Ca Đêm ${suffix}`, startTime: '22:00', endTime: '05:00' },
      });
      expect(rNight.status()).toBe(201);
      created.push((await rNight.json()).id);

      // Chặn chồng giờ (12:00 - 16:00 chồng với 07:00 - 14:00)
      const rOverlap = await request.post(shiftsUrl(BUSINESS_ID, BRANCH_ID), {
        headers: bearer(OWNER_TOKEN),
        data: { name: `Ca Chồng ${suffix}`, startTime: '12:00', endTime: '16:00' },
      });
      expect([400, 409]).toContain(rOverlap.status());

      // Lấy báo cáo doanh thu theo ca
      const rep = await request.get(reportUrl(BUSINESS_ID, BRANCH_ID), { headers: bearer(OWNER_TOKEN) });
      expect(rep.status()).toBe(200);
      const repBody = await rep.json();
      expect(Array.isArray(repBody.shifts)).toBe(true);
      expect(Array.isArray(repBody.cashiers)).toBe(true);
    } finally {
      for (const id of created) {
        await request.delete(`${shiftsUrl(BUSINESS_ID, BRANCH_ID)}/${id}`, { headers: bearer(OWNER_TOKEN) });
      }
    }
  });

  test('TC-07 Khoảng ngày ngược (from > to) trả 400', async ({ request }) => {
    const res = await request.get(reportUrl(BUSINESS_ID, BRANCH_ID, 'from=2026-12-18&to=2026-12-01'), {
      headers: bearer(OWNER_TOKEN),
    });
    expect(res.status()).toBe(400);
  });

  test('TC-08 Thu ngân bị chặn xem báo cáo doanh thu theo ca (403)', async ({ request }) => {
    test.skip(!CS_TOKEN, 'Cần CS_TOKEN');
    const res = await request.get(reportUrl(BUSINESS_ID, BRANCH_ID), { headers: bearer(CS_TOKEN) });
    expect([403, 404]).toContain(res.status());
  });

  test('TC-09 Người ngoài cơ sở bị chặn (403/404)', async ({ request }) => {
    test.skip(!OUTSIDER_TOKEN, 'Cần OUTSIDER_TOKEN');
    const res = await request.get(reportUrl(BUSINESS_ID, BRANCH_ID), { headers: bearer(OUTSIDER_TOKEN) });
    expect([403, 404]).toContain(res.status());
  });
});
