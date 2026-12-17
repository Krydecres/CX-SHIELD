// SCRUM-385 — Kiểm thử tự động [E23.2] Webhook gửi sự kiện ra ngoài (code SCRUM-283)
// Chạy: npx playwright test e2e/scrum_283_webhooks.spec.js
//
// Nhóm A (TC-01..TC-06) không cần tài khoản, chạy được trong CI.
// Nhóm B (TC-07..TC-13) cần biến môi trường của một tài khoản OWNER thử nghiệm:
//   API_TOKEN    JWT của tài khoản OWNER
//   BUSINESS_ID  id cơ sở của tài khoản đó
//   BRANCH_ID    id một chi nhánh của cơ sở
// Không ghi cứng token / mật khẩu trong file này. Webhook thử do script tự tạo và tự xoá.
// Gửi thử tới https://example.com (tên miền dành riêng để thử) nên lần gửi ghi FAILED là đúng.

const { test, expect } = require('@playwright/test');

const API_TOKEN = process.env.API_TOKEN;
const BUSINESS_ID = process.env.BUSINESS_ID;
const BRANCH_ID = process.env.BRANCH_ID;
const HAS_OWNER = Boolean(API_TOKEN && BUSINESS_ID && BRANCH_ID);

const FAKE_BIZ = '00000000-0000-0000-0000-000000000001';
const FAKE_BRANCH = '00000000-0000-0000-0000-000000000002';
const FAKE_HOOK = '00000000-0000-0000-0000-000000000003';
const FAKE_JWT = 'gia.mao.token';

const hooksUrl = (biz = BUSINESS_ID, branch = BRANCH_ID) =>
  `/api/v1/businesses/${biz}/branches/${branch}/webhooks`;
const auth = () => ({ Authorization: `Bearer ${API_TOKEN}` });
const body = (over = {}) => ({
  name: 'QA tu dong webhook',
  targetType: 'SLACK',
  endpointUrl: 'https://example.com/cx-shield-qa-auto',
  events: ['new_review'],
  isActive: true,
  ...over,
});

test.describe('SCRUM-283 [E23.2] Webhook — không cần tài khoản', () => {
  test('TC-01 Xem danh sách webhook khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.get(hooksUrl(FAKE_BIZ, FAKE_BRANCH));
    expect(res.status()).toBe(401);
  });

  test('TC-02 Tạo webhook khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.post(hooksUrl(FAKE_BIZ, FAKE_BRANCH), { data: body() });
    expect(res.status()).toBe(401);
  });

  test('TC-03 Xem lịch sử gửi khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.get(`${hooksUrl(FAKE_BIZ, FAKE_BRANCH)}/deliveries`);
    expect(res.status()).toBe(401);
  });

  test('TC-04 Gửi thử webhook khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.post(`${hooksUrl(FAKE_BIZ, FAKE_BRANCH)}/${FAKE_HOOK}/test`);
    expect(res.status()).toBe(401);
  });

  test('TC-05 Xoá webhook với token giả mạo bị từ chối 401', async ({ request }) => {
    const res = await request.delete(`${hooksUrl(FAKE_BIZ, FAKE_BRANCH)}/${FAKE_HOOK}`, {
      headers: { Authorization: `Bearer ${FAKE_JWT}` },
    });
    expect(res.status()).toBe(401);
  });

  test('TC-06 Phản hồi lỗi không lộ thông tin kỹ thuật', async ({ request }) => {
    const res = await request.post(hooksUrl(FAKE_BIZ, FAKE_BRANCH), {
      headers: { Authorization: `Bearer ${FAKE_JWT}` },
      data: body(),
    });
    expect(res.status()).toBeLessThan(500);
    const text = await res.text();
    expect(text).not.toMatch(/Exception|stack|SQL|org\.springframework/i);
  });
});

test.describe('SCRUM-283 [E23.2] Webhook — cần tài khoản OWNER thử nghiệm', () => {
  test.skip(!HAS_OWNER, 'Thiếu API_TOKEN / BUSINESS_ID / BRANCH_ID');

  test('TC-07 URL http (không phải https) bị từ chối 422', async ({ request }) => {
    const res = await request.post(hooksUrl(), { headers: auth(), data: body({ endpointUrl: 'http://example.com/x' }) });
    expect(res.status()).toBe(422);
    expect(await res.json()).toMatchObject({ code: 'INVALID_WEBHOOK_URL' });
  });

  test('TC-08 URL trỏ về mạng nội bộ bị từ chối 422', async ({ request }) => {
    for (const url of ['https://localhost/hook', 'https://127.0.0.1/hook', 'https://192.168.1.10/hook']) {
      const res = await request.post(hooksUrl(), { headers: auth(), data: body({ endpointUrl: url }) });
      expect(res.status(), url).toBe(422);
    }
  });

  test('TC-09 Bỏ trống tên hoặc không chọn sự kiện bị từ chối 400', async ({ request }) => {
    const noName = await request.post(hooksUrl(), { headers: auth(), data: body({ name: '' }) });
    expect(noName.status()).toBe(400);
    const noEvent = await request.post(hooksUrl(), { headers: auth(), data: body({ events: [] }) });
    expect(noEvent.status()).toBe(400);
  });

  test('TC-10 Sự kiện không hỗ trợ bị từ chối 422', async ({ request }) => {
    const res = await request.post(hooksUrl(), { headers: auth(), data: body({ events: ['khong_ton_tai'] }) });
    expect(res.status()).toBe(422);
  });

  test('TC-11..13 Tạo, gửi thử, xem lịch sử rồi xoá webhook', async ({ request }) => {
    const created = await request.post(hooksUrl(), { headers: auth(), data: body() });
    expect(created.status()).toBeLessThan(300);
    const hook = await created.json();
    try {
      // TC-11 danh sách có webhook vừa tạo, URL được che bớt
      const list = await (await request.get(hooksUrl(), { headers: auth() })).json();
      expect(list.some((w) => w.id === hook.id)).toBeTruthy();

      // TC-12 gửi thử ghi lịch sử (example.com từ chối POST nên FAILED)
      const sent = await request.post(`${hooksUrl()}/${hook.id}/test`, { headers: auth() });
      expect(sent.status()).toBe(200);
      const deliveries = await (await request.get(`${hooksUrl()}/deliveries?limit=10`, { headers: auth() })).json();
      expect(deliveries.length).toBeGreaterThan(0);
    } finally {
      // TC-13 xoá webhook
      const del = await request.delete(`${hooksUrl()}/${hook.id}`, { headers: auth() });
      expect(del.status()).toBe(204);
    }
  });
});
