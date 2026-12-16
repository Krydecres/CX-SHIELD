// SCRUM-370 — Kiểm thử tự động [E21.1] Kênh đánh giá theo ngành (story SCRUM-172, task code SCRUM-278, màn D3-08)
// Chạy: npx playwright test e2e/scrum_278_e21_1_review_platforms.spec.js
//
// Nhóm A không cần tài khoản (CI). Nhóm B cần tài khoản thử:
//   OWNER_TOKEN, CS_TOKEN, BRANCH_ID (chi nhánh THỬ), BRANCH2_ID (chi nhánh CS_TOKEN không quản lý)
//   QR_CODE  mã QR của BRANCH_ID (ca điều hướng 5 sao)

const { test, expect } = require('@playwright/test');

const { OWNER_TOKEN, CS_TOKEN, BRANCH_ID, QR_CODE } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const url = (branch) => `/api/v1/branches/${branch}/review-platforms`;
const item = (name, link, weight, active = true) => ({
  platformName: name, reviewDirectUrl: link, routingWeightPercent: weight, isActive: active,
});
const TRIP = 'https://www.tripadvisor.com/qa-cxshield';
const FANPAGE = 'https://www.facebook.com/qa.cxshield';

test.describe('SCRUM-278 [E21.1] Kênh đánh giá — không cần tài khoản', () => {
  test('TC-01 Xem cấu hình khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.get(url(FAKE))).status()).toBe(401);
  });

  test('TC-02 Lưu cấu hình khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.put(url(FAKE), { data: { platforms: [item('TripAdvisor', TRIP, 100)] } });
    expect(res.status()).toBe(401);
  });
});

test.describe('SCRUM-278 [E21.1] Kênh đánh giá — có tài khoản', () => {
  test.skip(!OWNER_TOKEN || !BRANCH_ID, 'Cần OWNER_TOKEN và BRANCH_ID');

  test('TC-03 Tỷ lệ > 100 cho một kênh trả 400 VALIDATION_ERROR', async ({ request }) => {
    const res = await request.put(url(BRANCH_ID), {
      headers: bearer(OWNER_TOKEN), data: { platforms: [item('TripAdvisor', TRIP, 150)] },
    });
    expect(res.status()).toBe(400);
  });

  test('TC-04 Tổng tỷ lệ các kênh bật khác 100% trả 400', async ({ request }) => {
    test.fail(true, 'SCRUM-623 — ResponseStatusException đang thành 500');
    const res = await request.put(url(BRANCH_ID), {
      headers: bearer(OWNER_TOKEN), data: { platforms: [item('TripAdvisor', TRIP, 90)] },
    });
    expect(res.status()).toBe(400);
  });

  test('TC-05 URL chỉ có "https://" bị từ chối', async ({ request }) => {
    test.fail(true, 'SCRUM-623 — chỉ kiểm tra tiền tố http(s)://');
    const res = await request.put(url(BRANCH_ID), {
      headers: bearer(OWNER_TOKEN), data: { platforms: [item('TripAdvisor', 'https://', 100)] },
    });
    expect(res.status()).toBe(400);
  });

  test('TC-06 Lưu TripAdvisor 60% + Fanpage 40% thành công và đọc lại đúng', async ({ request }) => {
    const res = await request.put(url(BRANCH_ID), {
      headers: bearer(OWNER_TOKEN),
      data: { platforms: [item('TripAdvisor', TRIP, 60), item('Fanpage', FANPAGE, 40)] },
    });
    expect(res.status()).toBe(200);
    const saved = (await res.json()).platforms;
    expect(saved.map((p) => [p.platformName, Number(p.routingWeightPercent)])).toEqual(
      expect.arrayContaining([['TripAdvisor', 60], ['Fanpage', 40]]),
    );
  });

  test('TC-07 Khách chấm 5 sao được điều hướng tới một trong các kênh đang bật', async ({ request }) => {
    test.skip(!QR_CODE, 'Cần QR_CODE của BRANCH_ID');
    test.fail(true, 'SCRUM-628 — kênh cũ không có trong yêu cầu lưu vẫn đang bật');
    const seen = new Set();
    for (let i = 0; i < 10; i += 1) {
      const session = (await (await request.get(`/api/v1/surveys/qr/${QR_CODE}`)).json()).data;
      const rate = (await (await request.post('/api/v1/surveys/rate', {
        data: { sessionId: session.sessionId, starRating: 5 },
      })).json()).data;
      expect([TRIP, FANPAGE]).toContain(rate.reviewDirectUrl);
      seen.add(rate.reviewDirectUrl);
    }
    expect(seen.size).toBeGreaterThan(0);
  });

  test('TC-08 Người không có quyền xem chi nhánh nhận 403/404 (không phải 500)', async ({ request }) => {
    test.skip(!CS_TOKEN, 'Cần CS_TOKEN');
    test.fail(true, 'SCRUM-623 — đang trả 500');
    const res = await request.get(url(BRANCH_ID), { headers: bearer(CS_TOKEN) });
    expect([403, 404]).toContain(res.status());
  });
});
