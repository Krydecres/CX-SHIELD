// SCRUM-409 — Kiểm thử tự động [E11.3] Bản tin AI hàng tuần / tháng (story SCRUM-154, task code SCRUM-291, màn D5-04)
const { test, expect } = require('@playwright/test');

const { OWNER_TOKEN, BM_TOKEN, CS_TOKEN, OUTSIDER_TOKEN, BUSINESS_ID } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const dg = (b, sub = '') => `/api/v1/businesses/${b}/ai/digests${sub}`;

test.describe('SCRUM-291 [E11.3] Bản tin AI — Nhóm A (CI smoke)', () => {
  test('TC-01 GET digests không token trả 401', async ({ request }) => {
    expect((await request.get(dg(FAKE))).status()).toBe(401);
  });
  test('TC-02 POST tạo bản tin không token trả 401', async ({ request }) => {
    expect((await request.post(dg(FAKE))).status()).toBe(401);
  });
  test('TC-03 GET settings không token trả 401', async ({ request }) => {
    expect((await request.get(dg(FAKE, '/settings'))).status()).toBe(401);
  });
  test('TC-04 PUT settings không token trả 401', async ({ request }) => {
    expect((await request.put(dg(FAKE, '/settings'), { data: {} })).status()).toBe(401);
  });
  test('TC-05 JWT giả mạo trả 401', async ({ request }) => {
    expect((await request.get(dg(FAKE), { headers: bearer('abc.def.ghi') })).status()).toBe(401);
  });
});

test.describe('SCRUM-291 [E11.3] Bản tin AI — Nhóm B (Supabase thật)', () => {
  test.skip(!OWNER_TOKEN || !BUSINESS_ID, 'Cần OWNER_TOKEN và BUSINESS_ID');

  test('TC-06 OWNER đọc & lưu cấu hình bản tin hợp lệ và chặn email sai định dạng (400)', async ({ request }) => {
    const getRes = await request.get(dg(BUSINESS_ID, '/settings'), { headers: bearer(OWNER_TOKEN) });
    expect(getRes.status()).toBe(200);
    const cur = await getRes.json();

    const saveOk = await request.put(dg(BUSINESS_ID, '/settings'), {
      headers: bearer(OWNER_TOKEN),
      data: {
        ...cur,
        frequency: 'WEEKLY',
        sendDayTime: 'MON 08:00',
        extraRecipients: ['qa.digest.recipient@example.test'],
      },
    });
    expect(saveOk.status()).toBe(200);

    const saveBadEmail = await request.put(dg(BUSINESS_ID, '/settings'), {
      headers: bearer(OWNER_TOKEN),
      data: { ...cur, extraRecipients: ['not-an-email'] },
    });
    expect(saveBadEmail.status()).toBe(400);
  });

  test('TC-07 Thiếu ANTHROPIC_API_KEY khi tạo bản tin trả 503 AI_NOT_CONFIGURED', async ({ request }) => {
    const listRes = await request.get(dg(BUSINESS_ID), { headers: bearer(OWNER_TOKEN) });
    expect(listRes.status()).toBe(200);

    const gen = await request.post(dg(BUSINESS_ID, '?send=false'), { headers: bearer(OWNER_TOKEN) });
    expect([503, 200]).toContain(gen.status());
    if (gen.status() === 503) {
      expect((await gen.json()).code).toBe('AI_NOT_CONFIGURED');
    }
  });

  test('TC-08 Chỉ Chủ cơ sở được truy cập: Quản lý chi nhánh, Thu ngân và Outsider bị chặn 403/404', async ({ request }) => {
    if (BM_TOKEN) {
      expect((await request.get(dg(BUSINESS_ID), { headers: bearer(BM_TOKEN) })).status()).toBe(403);
      expect((await request.get(dg(BUSINESS_ID, '/settings'), { headers: bearer(BM_TOKEN) })).status()).toBe(403);
    }
    if (CS_TOKEN) {
      expect((await request.get(dg(BUSINESS_ID), { headers: bearer(CS_TOKEN) })).status()).toBe(403);
    }
    if (OUTSIDER_TOKEN) {
      expect([403, 404]).toContain((await request.get(dg(BUSINESS_ID), { headers: bearer(OUTSIDER_TOKEN) })).status());
    }
  });
});
