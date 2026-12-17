// SCRUM-382 — Kiểm thử tự động [E23.1] Quản lý API key (story SCRUM-176, code SCRUM-282)
// Chạy: npx playwright test e2e/scrum_282_api_keys.spec.js
//
// Nhóm A (TC-01..TC-05) không cần tài khoản, chạy được trong CI.
// Nhóm B (TC-06..TC-12) cần biến môi trường của một tài khoản OWNER thử nghiệm:
//   API_TOKEN      JWT Supabase của tài khoản OWNER
//   BUSINESS_ID    id cơ sở của tài khoản đó
//   BRANCH_ID      id một chi nhánh của cơ sở
//   OTHER_BRANCH_ID (tuỳ chọn) id chi nhánh khác cùng cơ sở để kiểm tra chặn chéo chi nhánh
// Không ghi cứng token / mật khẩu trong file này. Dữ liệu thử do script tự tạo và tự thu hồi.

const { test, expect } = require('@playwright/test');

const API_TOKEN = process.env.API_TOKEN;
const BUSINESS_ID = process.env.BUSINESS_ID;
const BRANCH_ID = process.env.BRANCH_ID;
const OTHER_BRANCH_ID = process.env.OTHER_BRANCH_ID;
const HAS_OWNER = Boolean(API_TOKEN && BUSINESS_ID && BRANCH_ID);

const FAKE_BIZ = '00000000-0000-0000-0000-000000000001';
const FAKE_BRANCH = '00000000-0000-0000-0000-000000000002';

const keysUrl = (biz = BUSINESS_ID, branch = BRANCH_ID) =>
  `/api/v1/businesses/${biz}/branches/${branch}/api-keys`;
const auth = () => ({ Authorization: `Bearer ${API_TOKEN}` });

test.describe('SCRUM-282 [E23.1] API key — không cần tài khoản', () => {
  test('TC-01 Gọi API quản lý key khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.get(keysUrl(FAKE_BIZ, FAKE_BRANCH));
    expect(res.status()).toBe(401);
  });

  test('TC-02 API ngoài thiếu header X-API-Key trả 401 MISSING_API_KEY', async ({ request }) => {
    const res = await request.get('/api/v1/external/reviews');
    expect(res.status()).toBe(401);
    expect(await res.json()).toMatchObject({ code: 'MISSING_API_KEY' });
  });

  test('TC-03 API ngoài với X-API-Key chỉ có khoảng trắng trả 401 MISSING_API_KEY', async ({ request }) => {
    const res = await request.get('/api/v1/external/customers', { headers: { 'X-API-Key': '   ' } });
    expect(res.status()).toBe(401);
    expect(await res.json()).toMatchObject({ code: 'MISSING_API_KEY' });
  });

  test('TC-04 API ngoài với key không tồn tại trả 401 INVALID_API_KEY', async ({ request }) => {
    const res = await request.get('/api/v1/external/reviews', {
      headers: { 'X-API-Key': 'cxs_live_khong_ton_tai_0000000000' },
    });
    expect(res.status()).toBe(401);
    expect(await res.json()).toMatchObject({ code: 'INVALID_API_KEY' });
  });

  test('TC-05 API ngoài với tham số branchId sai định dạng trả 400', async ({ request }) => {
    const res = await request.get('/api/v1/external/reviews?branchId=abc', {
      headers: { 'X-API-Key': 'cxs_live_khong_ton_tai_0000000000' },
    });
    expect(res.status()).toBe(400);
  });
});

test.describe('SCRUM-282 [E23.1] API key — vòng đời key với tài khoản OWNER', () => {
  test.skip(!HAS_OWNER, 'Cần API_TOKEN, BUSINESS_ID, BRANCH_ID của tài khoản OWNER thử nghiệm');

  const created = [];

  test.afterAll(async ({ request }) => {
    for (const id of created) {
      await request.post(`${keysUrl()}/${id}/revoke`, { headers: auth() });
    }
  });

  test('TC-06 Tạo key: trả 201, plainKey bắt đầu cxs_live_, keyPrefix 16 ký tự', async ({ request }) => {
    const res = await request.post(keysUrl(), { headers: auth(), data: { name: 'QA SCRUM-382 TC-06' } });
    expect(res.status()).toBe(201);
    const body = await res.json();
    created.push(body.id);
    expect(body.plainKey).toMatch(/^cxs_live_/);
    expect(body.keyPrefix).toBe(body.plainKey.substring(0, 16));
    expect(body.status).toBe('ACTIVE');
  });

  test('TC-07 Danh sách key không bao giờ trả plainKey / keyHash', async ({ request }) => {
    const res = await request.get(keysUrl(), { headers: auth() });
    expect(res.status()).toBe(200);
    const list = await res.json();
    expect(Array.isArray(list)).toBe(true);
    for (const key of list) {
      expect(key).not.toHaveProperty('plainKey');
      expect(key).not.toHaveProperty('keyHash');
    }
  });

  test('TC-08 Tên key rỗng trả 400', async ({ request }) => {
    const res = await request.post(keysUrl(), { headers: auth(), data: { name: '   ' } });
    expect(res.status()).toBe(400);
  });

  test('TC-09 Tên key dài 101 ký tự trả 400', async ({ request }) => {
    const res = await request.post(keysUrl(), { headers: auth(), data: { name: 'a'.repeat(101) } });
    expect(res.status()).toBe(400);
  });

  test('TC-10 Dùng key vừa tạo đọc reviews: 200, có phân trang, size bị giới hạn 100', async ({ request }) => {
    const res = await request.post(keysUrl(), { headers: auth(), data: { name: 'QA SCRUM-382 TC-10' } });
    expect(res.status()).toBe(201);
    const key = await res.json();
    created.push(key.id);

    const reviews = await request.get('/api/v1/external/reviews?page=0&size=500', {
      headers: { 'X-API-Key': key.plainKey },
    });
    expect(reviews.status()).toBe(200);
    const page = await reviews.json();
    expect(page).toMatchObject({ page: 0, size: 100 });
    expect(Array.isArray(page.items)).toBe(true);

    const customers = await request.get('/api/v1/external/customers', { headers: { 'X-API-Key': key.plainKey } });
    expect(customers.status()).toBe(200);

    if (OTHER_BRANCH_ID) {
      const cross = await request.get(`/api/v1/external/reviews?branchId=${OTHER_BRANCH_ID}`, {
        headers: { 'X-API-Key': key.plainKey },
      });
      expect(cross.status()).toBe(403);
      expect(await cross.json()).toMatchObject({ code: 'BRANCH_FORBIDDEN' });
    }
  });

  test('TC-11 Thu hồi key: key cũ bị từ chối 401, tạo lại cấp key mới dùng được', async ({ request }) => {
    const res = await request.post(keysUrl(), { headers: auth(), data: { name: 'QA SCRUM-382 TC-11' } });
    const key = await res.json();
    created.push(key.id);

    const revoked = await request.post(`${keysUrl()}/${key.id}/revoke`, { headers: auth() });
    expect(revoked.status()).toBe(200);
    expect(await revoked.json()).toMatchObject({ status: 'REVOKED' });

    const denied = await request.get('/api/v1/external/reviews', { headers: { 'X-API-Key': key.plainKey } });
    expect(denied.status()).toBe(401);

    const regen = await request.post(`${keysUrl()}/${key.id}/regenerate`, { headers: auth() });
    expect(regen.status()).toBe(200);
    const fresh = await regen.json();
    created.push(fresh.id);
    expect(fresh.plainKey).not.toBe(key.plainKey);

    const ok = await request.get('/api/v1/external/reviews', { headers: { 'X-API-Key': fresh.plainKey } });
    expect(ok.status()).toBe(200);
  });

  test('TC-12 Request log ghi lại lượt gọi API ngoài, không chứa plainKey', async ({ request }) => {
    const logs = await request.get(`${keysUrl()}/logs?limit=20`, { headers: auth() });
    expect(logs.status()).toBe(200);
    const rows = await logs.json();
    expect(rows.length).toBeGreaterThan(0);
    expect(JSON.stringify(rows)).not.toContain('cxs_live_');
  });
});
