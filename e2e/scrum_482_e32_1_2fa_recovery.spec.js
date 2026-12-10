// SCRUM-500 — Kiểm thử tự động [E32.1] Bật 2FA, đổi mật khẩu và khôi phục tài khoản
// (story SCRUM-466, task code SCRUM-482 — Hiếu Vũ Đức, màn D6-01)
// Chạy: npx playwright test e2e/scrum_482_e32_1_2fa_recovery.spec.js
//
// Nhóm A (TC-01..TC-07) không cần tài khoản, chạy được trong CI (backend profile smoke).
// Nhóm B (TC-08..TC-11) cần biến môi trường của tài khoản OWNER thử nghiệm, backend nối Supabase nhóm:
//   API_TOKEN     JWT Supabase (phiên aal1, tài khoản CHƯA bật 2FA)
//   KNOWN_EMAIL   (tuỳ chọn) email một tài khoản có thật nhưng chưa có số điện thoại
// Không ghi cứng token / mật khẩu trong file này.

const { test, expect } = require('@playwright/test');

const API_TOKEN = process.env.API_TOKEN;
const KNOWN_EMAIL = process.env.KNOWN_EMAIL;
const UNKNOWN_EMAIL = 'khongtontai-qa-scrum500@example.com';
const auth = () => ({ Authorization: `Bearer ${API_TOKEN}` });

test.describe('SCRUM-482 [E32.1] 2FA & khôi phục — không cần tài khoản', () => {
  test('TC-01 Xem trạng thái 2FA khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.get('/api/v1/security/2fa');
    expect(res.status()).toBe(401);
  });

  test('TC-02 Bật 2FA với JWT sai định dạng bị từ chối 401', async ({ request }) => {
    const res = await request.post('/api/v1/security/2fa/enable', {
      headers: { Authorization: 'Bearer abc.def.ghi' },
    });
    expect(res.status()).toBe(401);
  });

  test('TC-03 Yêu cầu mã khôi phục với email rỗng trả 400 VALIDATION_ERROR', async ({ request }) => {
    const res = await request.post('/api/v1/public/auth/recovery/request', { data: {} });
    expect(res.status()).toBe(400);
    const body = await res.json();
    expect(body.code).toBe('VALIDATION_ERROR');
    expect(body.fieldErrors.email).toBe('Vui lòng nhập email.');
  });

  test('TC-04 Yêu cầu mã khôi phục với email sai định dạng trả 400', async ({ request }) => {
    const res = await request.post('/api/v1/public/auth/recovery/request', { data: { email: 'khong-phai-email' } });
    expect(res.status()).toBe(400);
    expect((await res.json()).fieldErrors.email).toBe('Email không hợp lệ.');
  });

  test('TC-05 Email không tồn tại nhận câu trả lời chung, không lộ tài khoản', async ({ request }) => {
    const res = await request.post('/api/v1/public/auth/recovery/request', { data: { email: UNKNOWN_EMAIL } });
    expect(res.status()).toBe(200);
    const body = await res.json();
    expect(body).toMatchObject({ accepted: true, channel: 'EMAIL', maskedPhone: null });
    expect(body.message).toContain('Nếu tài khoản tồn tại');
  });

  // Chính sách mật khẩu chung sau SCRUM-587: 10–72 ký tự, có chữ hoa và chữ số.
  // Giá trị thử sinh bằng code (không phải mật khẩu thật) để công cụ quét secret không báo nhầm.
  const onlyLowercase = 'k'.repeat(12);
  const policyCompliant = 'Q' + 'k'.repeat(9) + '2026';

  test('TC-06 Đặt lại mật khẩu mới đủ dài nhưng thiếu chữ hoa / số bị từ chối 400 WEAK_PASSWORD', async ({ request }) => {
    const res = await request.post('/api/v1/public/auth/recovery/verify', {
      data: { email: UNKNOWN_EMAIL, code: '123456', newPassword: onlyLowercase },
    });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('WEAK_PASSWORD');
  });

  test('TC-07 Đặt lại mật khẩu với mã OTP sai trả 400 INVALID_RECOVERY_CODE', async ({ request }) => {
    const res = await request.post('/api/v1/public/auth/recovery/verify', {
      data: { email: UNKNOWN_EMAIL, code: '000000', newPassword: policyCompliant },
    });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('INVALID_RECOVERY_CODE');
  });
});

test.describe('SCRUM-482 [E32.1] 2FA & khôi phục — tài khoản OWNER thử nghiệm', () => {
  test.skip(!API_TOKEN, 'Cần API_TOKEN của tài khoản OWNER thử nghiệm');

  test('TC-08 Tài khoản chưa bật 2FA: trạng thái enabled=false, 0 mã dự phòng', async ({ request }) => {
    const res = await request.get('/api/v1/security/2fa', { headers: auth() });
    expect(res.status()).toBe(200);
    expect(await res.json()).toMatchObject({ enabled: false, method: 'TOTP', remainingRecoveryCodes: 0 });
  });

  test('TC-09 Bật 2FA khi phiên chưa xác thực mã OTP (aal1) bị từ chối 400 MFA_NOT_VERIFIED', async ({ request }) => {
    const res = await request.post('/api/v1/security/2fa/enable', { headers: auth() });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('MFA_NOT_VERIFIED');
  });

  test('TC-10 Chính sách đổi mật khẩu định kỳ 90 ngày', async ({ request }) => {
    const res = await request.get('/api/v1/security/password-policy', { headers: auth() });
    expect(res.status()).toBe(200);
    const body = await res.json();
    expect(body.maxAgeDays).toBe(90);
    expect(typeof body.expired).toBe('boolean');
  });

  test('TC-11 Email có thật và email không tồn tại nhận cùng một câu trả lời', async ({ request }) => {
    test.skip(!KNOWN_EMAIL, 'Cần KNOWN_EMAIL');
    // Lỗi đã biết: email có thật trả câu khác nên dò được email đã đăng ký. Bỏ test.fail khi bug được sửa.
    test.fail(true, 'SCRUM-585: lộ email đã đăng ký qua API khôi phục');
    const unknown = await (await request.post('/api/v1/public/auth/recovery/request', { data: { email: UNKNOWN_EMAIL } })).json();
    const known = await (await request.post('/api/v1/public/auth/recovery/request', { data: { email: KNOWN_EMAIL } })).json();
    expect(known.message).toBe(unknown.message);
  });
});
