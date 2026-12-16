// SCRUM-361 — Kiểm thử tự động [E9.1] Thu SĐT và gửi tin cảm ơn qua Zalo / SMS (story SCRUM-146, task code SCRUM-275, màn M2-01)
// Chạy: npx playwright test e2e/scrum_275_e9_1_thank_you.spec.js
//
// Nhóm A không cần tài khoản, không ghi CSDL (CI): kiểm tra dữ liệu đầu vào của API công khai.
// Nhóm B cần backend nối CSDL: BUSINESS_ID (cơ sở THỬ đã có quà tri ân), OWNER_TOKEN.
// Chỉ dùng số điện thoại giả 09000xxxxx, không dùng số thật của khách.

const { test, expect } = require('@playwright/test');

const { OWNER_TOKEN, BUSINESS_ID } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const CLAIM = '/api/v1/public/rewards/claim';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const testPhone = () => `09000${String(Date.now()).slice(-5)}`;

test.describe('SCRUM-275 [E9.1] Nhận ưu đãi — kiểm tra dữ liệu (không cần tài khoản)', () => {
  test('TC-01 SĐT sai định dạng trả 400 với lỗi ô phone', async ({ request }) => {
    const res = await request.post(CLAIM, { data: { businessId: FAKE, phone: '12345', channel: 'ZALO' } });
    expect(res.status()).toBe(400);
    expect((await res.json()).fieldErrors).toHaveProperty('phone');
  });

  test('TC-02 Kênh không hỗ trợ (EMAIL) trả 400', async ({ request }) => {
    const res = await request.post(CLAIM, { data: { businessId: FAKE, phone: '0900000001', channel: 'EMAIL' } });
    expect(res.status()).toBe(400);
    expect((await res.json()).fieldErrors).toHaveProperty('channel');
  });

  test('TC-03 Thiếu mã cơ sở trả 400', async ({ request }) => {
    const res = await request.post(CLAIM, { data: { phone: '0900000001', channel: 'SMS' } });
    expect(res.status()).toBe(400);
  });

  test('TC-04 Cấu hình thời gian gửi khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.put(`/api/v1/businesses/${FAKE}/reward-settings`, { data: { thankYouDelayMinutes: 15 } });
    expect(res.status()).toBe(401);
  });
});

test.describe('SCRUM-275 [E9.1] Nhận ưu đãi — có CSDL', () => {
  test.skip(!BUSINESS_ID, 'Cần BUSINESS_ID của cơ sở thử đã cấu hình quà');

  test('TC-05 Nhận ưu đãi cấp mã voucher, nhận lại cùng SĐT trả lại đúng mã cũ', async ({ request }) => {
    const phone = testPhone();
    const first = await request.post(CLAIM, { data: { businessId: BUSINESS_ID, phone, channel: 'ZALO' } });
    expect(first.status()).toBe(201);
    const a = await first.json();
    expect(a.voucherCode).toMatch(/^CX-[0-9A-F]{6}$/);
    const again = await (await request.post(CLAIM, { data: { businessId: BUSINESS_ID, phone, channel: 'ZALO' } })).json();
    expect(again.voucherCode).toBe(a.voucherCode);
  });

  test('TC-06 Tin cảm ơn được gửi thật (không ở chế độ mô phỏng)', async ({ request }) => {
    // SCRUM-619 đã sửa 16/12: cần backend có SMS_API_KEY + SMS_API_URL (nhà cung cấp thật hoặc máy chủ giả localhost).
    test.skip(!process.env.MESSAGING_PROVIDER || !OWNER_TOKEN, 'Cần MESSAGING_PROVIDER=1 (backend đã cấu hình nhà cung cấp SMS) và OWNER_TOKEN');
    await request.put(`/api/v1/businesses/${BUSINESS_ID}/reward-settings`, {
      headers: bearer(OWNER_TOKEN), data: { thankYouDelayMinutes: 0 },
    });
    const res = await request.post(CLAIM, { data: { businessId: BUSINESS_ID, phone: testPhone(), channel: 'SMS' } });
    const body = await res.json();
    expect(body.messageStatus).toBe('SENT');
  });

  test('TC-07 Khách không tự đặt được thời điểm gửi (delayMinutes bị bỏ qua)', async ({ request }) => {
    const res = await request.post(CLAIM, {
      data: { businessId: BUSINESS_ID, phone: testPhone(), channel: 'ZALO', delayMinutes: 525600 },
    });
    const body = await res.json();
    const days = (new Date(body.scheduledAt) - Date.now()) / 86400000;
    expect(days).toBeLessThan(2);
  });

  test('TC-08 Chủ cơ sở đặt thời gian gửi > 1440 phút bị từ chối 400', async ({ request }) => {
    test.skip(!OWNER_TOKEN, 'Cần OWNER_TOKEN');
    const res = await request.put(`/api/v1/businesses/${BUSINESS_ID}/reward-settings`, {
      headers: bearer(OWNER_TOKEN), data: { thankYouDelayMinutes: 2000 },
    });
    expect(res.status()).toBe(400);
  });
});
