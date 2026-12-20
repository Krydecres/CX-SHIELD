// SCRUM-421 — Kiểm thử tự động [E25.3] Thống kê giới thiệu bạn bè (story SCRUM-182, task code SCRUM-295, màn D5-07)
// Chạy: npx playwright test e2e/scrum_295_e25_3_referral_analytics.spec.js
//
// Nhóm A không cần tài khoản (chạy trong CI, backend profile smoke).
// Nhóm B chạy trên backend nối Supabase thật với biến môi trường:
//   OWNER_TOKEN, BM_TOKEN, OUTSIDER_TOKEN, BUSINESS_ID, BRANCH_ID, BRANCH2_ID

const { test, expect } = require('@playwright/test');

const {
  OWNER_TOKEN,
  BM_TOKEN,
  OUTSIDER_TOKEN,
  BUSINESS_ID,
  BRANCH_ID,
  BRANCH2_ID,
} = process.env;

const FAKE_BIZ = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const url = (biz, query = '') =>
  `/api/v1/businesses/${biz}/referrals/analytics${query ? `?${query}` : ''}`;

test.describe('SCRUM-295 [E25.3] Thống kê giới thiệu — Nhóm A (CI smoke)', () => {
  test('TC-01 Gọi API thống kê giới thiệu khi chưa đăng nhập trả 401', async ({ request }) => {
    expect((await request.get(url(FAKE_BIZ))).status()).toBe(401);
  });

  test('TC-02 JWT giả mạo trả 401', async ({ request }) => {
    expect((await request.get(url(FAKE_BIZ), { headers: bearer('abc.def.ghi') })).status()).toBe(401);
  });

  test('TC-03 Header Authorization Bearer rỗng trả 401', async ({ request }) => {
    expect((await request.get(url(FAKE_BIZ), { headers: { Authorization: 'Bearer ' } })).status()).toBe(401);
  });

  test('TC-04 Phương thức POST không được hỗ trợ khi chưa đăng nhập trả 401', async ({ request }) => {
    expect((await request.post(url(FAKE_BIZ), { data: {} })).status()).toBe(401);
  });

  test('TC-05 Tham số days=0 khi chưa đăng nhập vẫn bị chặn 401 trước controller', async ({ request }) => {
    expect((await request.get(url(FAKE_BIZ, 'days=0'))).status()).toBe(401);
  });
});

test.describe('SCRUM-295 [E25.3] Thống kê giới thiệu — Nhóm B (Supabase thật)', () => {
  test.skip(!OWNER_TOKEN || !BUSINESS_ID, 'Cần OWNER_TOKEN và BUSINESS_ID');

  test('TC-06 Chủ cơ sở lấy thống kê mặc định 30 ngày khớp công thức tỷ lệ chuyển đổi và thứ hạng đại sứ', async ({ request }) => {
    const res = await request.get(url(BUSINESS_ID), { headers: bearer(OWNER_TOKEN) });
    expect(res.status()).toBe(200);
    const data = (await res.json()).data;
    expect(data.days).toBe(30);
    expect(data.totalReferrals).toBeGreaterThanOrEqual(1);
    expect(data.totalClicks).toBeGreaterThanOrEqual(1);
    expect(data.totalConversions).toBeGreaterThanOrEqual(1);

    const expectedRate =
      data.totalClicks > 0
        ? Math.round((Math.min(data.totalConversions, data.totalClicks) * 10000) / data.totalClicks) / 100
        : 0;
    expect(Number(data.conversionRatePercent)).toBeCloseTo(expectedRate, 2);

    // Xếp hạng tăng dần 1..n, ưu tiên conversions giảm dần -> clicks giảm dần
    data.topAmbassadors.forEach((a, idx) => {
      expect(a.rank).toBe(idx + 1);
      if (idx > 0) {
        const prev = data.topAmbassadors[idx - 1];
        const ordered =
          prev.conversions > a.conversions ||
          (prev.conversions === a.conversions && prev.clicks >= a.clicks);
        expect(ordered).toBe(true);
      }
    });
  });

  test('TC-07 Khoảng ngày biên days=1 và days=365 hợp lệ (200); days=0 và days=366 trả 422 INVALID_PERIOD', async ({ request }) => {
    expect((await request.get(url(BUSINESS_ID, 'days=1'), { headers: bearer(OWNER_TOKEN) })).status()).toBe(200);
    expect((await request.get(url(BUSINESS_ID, 'days=365'), { headers: bearer(OWNER_TOKEN) })).status()).toBe(200);

    const r0 = await request.get(url(BUSINESS_ID, 'days=0'), { headers: bearer(OWNER_TOKEN) });
    expect(r0.status()).toBe(422);
    expect((await r0.json()).code).toBe('INVALID_PERIOD');

    const r366 = await request.get(url(BUSINESS_ID, 'days=366'), { headers: bearer(OWNER_TOKEN) });
    expect(r366.status()).toBe(422);
    expect((await r366.json()).code).toBe('INVALID_PERIOD');
  });

  test('TC-08 Người ngoài cơ sở bị chặn 403 BUSINESS_FORBIDDEN', async ({ request }) => {
    test.skip(!OUTSIDER_TOKEN, 'Cần OUTSIDER_TOKEN');
    const res = await request.get(url(BUSINESS_ID), { headers: bearer(OUTSIDER_TOKEN) });
    expect(res.status()).toBe(403);
    expect((await res.json()).code).toBe('BUSINESS_FORBIDDEN');
  });

  test('TC-09 Lọc theo branchId hợp lệ trả 200 và branchId không thuộc quyền BM trả 404 BRANCH_NOT_FOUND', async ({ request }) => {
    test.skip(!BM_TOKEN || !BRANCH_ID || !BRANCH2_ID, 'Cần BM_TOKEN, BRANCH_ID, BRANCH2_ID');
    const okRes = await request.get(url(BUSINESS_ID, `branchId=${BRANCH_ID}`), { headers: bearer(BM_TOKEN) });
    expect(okRes.status()).toBe(200);

    const deniedRes = await request.get(url(BUSINESS_ID, `branchId=${BRANCH2_ID}`), { headers: bearer(BM_TOKEN) });
    expect(deniedRes.status()).toBe(404);
    expect((await deniedRes.json()).code).toBe('BRANCH_NOT_FOUND');
  });

  test('TC-10 [SCRUM-635] Quản lý chi nhánh không truyền branchId chỉ nhận số liệu chi nhánh mình được gán', async ({ request }) => {
    test.skip(!BM_TOKEN || !OWNER_TOKEN || !BRANCH_ID || !BRANCH2_ID, 'Cần BM_TOKEN, OWNER_TOKEN, BRANCH_ID, BRANCH2_ID');
    const bmDefaultRes = await request.get(url(BUSINESS_ID), { headers: bearer(BM_TOKEN) });
    expect(bmDefaultRes.status()).toBe(200);
    const bmDefault = (await bmDefaultRes.json()).data;

    const ownerBr1Res = await request.get(url(BUSINESS_ID, `branchId=${BRANCH_ID}`), { headers: bearer(OWNER_TOKEN) });
    expect(ownerBr1Res.status()).toBe(200);
    const ownerBr1 = (await ownerBr1Res.json()).data;

    const ownerBr2Res = await request.get(url(BUSINESS_ID, `branchId=${BRANCH2_ID}`), { headers: bearer(OWNER_TOKEN) });
    expect(ownerBr2Res.status()).toBe(200);
    const ownerBr2 = (await ownerBr2Res.json()).data;
    const br2Codes = new Set((ownerBr2.topAmbassadors || []).map((a) => a.code));

    expect(bmDefault.totalReferrals).toBe(ownerBr1.totalReferrals);
    expect(bmDefault.totalClicks).toBe(ownerBr1.totalClicks);
    expect(bmDefault.totalConversions).toBe(ownerBr1.totalConversions);
    for (const amb of bmDefault.topAmbassadors || []) {
      expect(br2Codes.has(amb.code)).toBe(false);
    }
  });
});
