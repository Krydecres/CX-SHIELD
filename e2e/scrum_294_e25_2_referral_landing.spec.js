// SCRUM-418 — Kiểm thử tự động [E25.2] Trang nhận quà cho người được giới thiệu (story SCRUM-181, task code SCRUM-294, màn M2-04)
// Chạy: npx playwright test e2e/scrum_294_e25_2_referral_landing.spec.js
//
// Nhóm A không cần tài khoản / CSDL (chạy trong CI, backend profile smoke).
// Nhóm B chạy trên backend nối Supabase thật với biến môi trường:
//   REFERRAL_CODE   mã giới thiệu hợp lệ tạo từ cơ sở thử
//   REFERRER_PHONE  SĐT của người giới thiệu (dùng để kiểm tra chặn tự giới thiệu 422)

const { test, expect } = require('@playwright/test');

const { REFERRAL_CODE, REFERRER_PHONE } = process.env;
const landingUrl = (code) => `/api/v1/public/referrals/${encodeURIComponent(code)}`;
const claimUrl = (code) => `/api/v1/public/referrals/${encodeURIComponent(code)}/claim`;

test.describe('SCRUM-294 [E25.2] Trang nhận quà giới thiệu — Nhóm A (CI smoke)', () => {
  test('TC-01 Mở mã giới thiệu không tồn tại trả 404 REFERRAL_NOT_FOUND', async ({ request }) => {
    const res = await request.get(landingUrl('NO_SUCH_REF_999'));
    expect(res.status()).toBe(404);
    const body = await res.json();
    expect(body.code).toBe('REFERRAL_NOT_FOUND');
  });

  test('TC-02 Mã giới thiệu sai định dạng ký tự đặc biệt trả 422 INVALID_REFERRAL_CODE', async ({ request }) => {
    const res = await request.get(landingUrl('bad code!!'));
    expect(res.status()).toBe(422);
    const body = await res.json();
    expect(body.code).toBe('INVALID_REFERRAL_CODE');
  });

  test('TC-03 Nhận voucher với SĐT rỗng trả 422 PHONE_REQUIRED', async ({ request }) => {
    const res = await request.post(claimUrl('NO_SUCH_REF_999'), {
      data: { refereePhone: '   ', refereeName: 'Khách thử' },
    });
    expect(res.status()).toBe(422);
    const body = await res.json();
    expect(body.code).toBe('PHONE_REQUIRED');
  });

  test('TC-04 Nhận voucher với SĐT sai định dạng VN trả 422 INVALID_PHONE', async ({ request }) => {
    const res = await request.post(claimUrl('NO_SUCH_REF_999'), {
      data: { refereePhone: '12345', refereeName: 'Khách thử' },
    });
    expect(res.status()).toBe(422);
    const body = await res.json();
    expect(body.code).toBe('INVALID_PHONE');
  });

  test('TC-05 Nhận voucher với SĐT hợp lệ nhưng mã giới thiệu không tồn tại trả 404', async ({ request }) => {
    const res = await request.post(claimUrl('NO_SUCH_REF_999'), {
      data: { refereePhone: '0987654321', refereeName: 'Khách thử' },
    });
    expect(res.status()).toBe(404);
    const body = await res.json();
    expect(body.code).toBe('REFERRAL_NOT_FOUND');
  });
});

test.describe('SCRUM-294 [E25.2] Trang nhận quà giới thiệu — Nhóm B (Supabase thật)', () => {
  test.skip(!REFERRAL_CODE, 'Cần biến môi trường REFERRAL_CODE');

  test('TC-06 Mở link giới thiệu công khai không cần đăng nhập tăng lượt click trong DB', async ({ request }) => {
    const r1 = await request.get(landingUrl(REFERRAL_CODE.toLowerCase()));
    expect(r1.status()).toBe(200);
    const b1 = (await r1.json()).data;
    expect(b1.code).toBe(REFERRAL_CODE.toUpperCase());
    expect(b1.businessName).toBeTruthy();
    expect(b1.rewardName).toBeTruthy();
    const clicks1 = b1.totalClicks;

    const r2 = await request.get(landingUrl(REFERRAL_CODE));
    expect(r2.status()).toBe(200);
    const b2 = (await r2.json()).data;
    expect(b2.totalClicks).toBeGreaterThanOrEqual(clicks1 + 1);
  });

  test('TC-07 Chặn tự giới thiệu bằng chính SĐT người mời (422 SELF_REFERRAL_NOT_ALLOWED)', async ({ request }) => {
    test.skip(!REFERRER_PHONE, 'Cần REFERRER_PHONE');
    const intl = REFERRER_PHONE.startsWith('0') ? `+84${REFERRER_PHONE.slice(1)}` : REFERRER_PHONE;
    const res = await request.post(claimUrl(REFERRAL_CODE), {
      data: { refereePhone: intl, refereeName: 'Tự giới thiệu' },
    });
    expect(res.status()).toBe(422);
    expect((await res.json()).code).toBe('SELF_REFERRAL_NOT_ALLOWED');
  });

  test('TC-08 Nhận voucher khách mới thành công và gọi lại cùng SĐT (+84/0) trả idempotent', async ({ request }) => {
    const phone = `09876${String(Date.now()).slice(-5)}`;
    const firstRes = await request.post(claimUrl(REFERRAL_CODE), {
      data: { refereePhone: phone, refereeName: 'Khách QA Auto' },
    });
    expect(firstRes.status()).toBe(200);
    const first = (await firstRes.json()).data;
    expect(first.alreadyClaimed).toBe(false);
    expect(first.voucherCode).toMatch(/^REF-[A-Z0-9]{6}$/);
    expect(first.voucherId).toBeTruthy();

    const intlPhone = `+84${phone.slice(1)}`;
    const secondRes = await request.post(claimUrl(REFERRAL_CODE), {
      data: { refereePhone: intlPhone, refereeName: 'Khách QA Auto' },
    });
    expect(secondRes.status()).toBe(200);
    const second = (await secondRes.json()).data;
    expect(second.alreadyClaimed).toBe(true);
    expect(second.voucherCode).toBe(first.voucherCode);
    expect(second.voucherId).toBe(first.voucherId);
  });
});
