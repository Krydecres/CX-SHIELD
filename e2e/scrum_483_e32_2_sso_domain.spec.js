// SCRUM-503 — Kiểm thử tự động [E32.2] Đăng nhập Google giới hạn domain
// (story SCRUM-467, task code SCRUM-483 — Hiếu Vũ Đức, màn D6-02)
// Chạy: npx playwright test e2e/scrum_483_e32_2_sso_domain.spec.js
//
// Nhóm A (TC-01..TC-06) không cần tài khoản, chạy được trong CI (backend profile smoke).
// Nhóm B (TC-07..TC-12) cần tài khoản OWNER thử nghiệm, backend nối Supabase nhóm:
//   API_TOKEN     JWT Supabase của OWNER
//   BUSINESS_ID   id cơ sở của OWNER đó
// Script tự tạo domain thử (qa-<thời gian>.example.com) và tự xoá ở cuối.

const { test, expect } = require('@playwright/test');

const API_TOKEN = process.env.API_TOKEN;
const BUSINESS_ID = process.env.BUSINESS_ID;
const HAS_OWNER = Boolean(API_TOKEN && BUSINESS_ID);
const FAKE_BIZ = '00000000-0000-0000-0000-000000000001';
const auth = () => ({ Authorization: `Bearer ${API_TOKEN}` });
const domainsUrl = (biz = BUSINESS_ID) => `/api/v1/businesses/${biz}/security/sso-domains`;

test.describe('SCRUM-483 [E32.2] Domain Google — không cần tài khoản', () => {
  test('TC-01 Email gmail.com không có chính sách domain', async ({ request }) => {
    const res = await request.get('/api/v1/public/auth/domain-policy?email=nhanvien@gmail.com');
    expect(res.status()).toBe(200);
    expect(await res.json()).toEqual({ hasPolicy: false, googleRequired: false, allowedDomain: null });
  });

  test('TC-02 Chuỗi không phải email / domain trả hasPolicy=false, không lỗi', async ({ request }) => {
    const res = await request.get('/api/v1/public/auth/domain-policy?email=' + encodeURIComponent('<script>'));
    expect(res.status()).toBe(200);
    expect((await res.json()).hasPolicy).toBe(false);
  });

  test('TC-03 Thiếu tham số email trả 400, không phải 500', async ({ request }) => {
    // Lỗi đã biết (cùng gốc SCRUM-559): thiếu tham số trả 500. Bỏ test.fail khi bug được sửa.
    test.fail(true, 'SCRUM-559: thiếu tham số / sai phương thức trả 500');
    const res = await request.get('/api/v1/public/auth/domain-policy');
    expect(res.status()).toBe(400);
  });

  test('TC-04 Xem danh sách domain khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.get(domainsUrl(FAKE_BIZ));
    expect(res.status()).toBe(401);
  });

  test('TC-05 Bật bắt buộc đăng nhập Google khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.put(`/api/v1/businesses/${FAKE_BIZ}/security/sso-enforce`, {
      data: { enforceSso: true },
    });
    expect(res.status()).toBe(401);
  });

  test('TC-06 Xem trạng thái SSO khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.get('/api/v1/security/sso-status');
    expect(res.status()).toBe(401);
  });
});

test.describe('SCRUM-483 [E32.2] Domain Google — tài khoản OWNER thử nghiệm', () => {
  test.skip(!HAS_OWNER, 'Cần API_TOKEN, BUSINESS_ID của OWNER thử nghiệm');
  test.describe.configure({ mode: 'serial' });

  const domain = `qa-${Date.now()}.example.com`;
  let policyId;

  test.afterAll(async ({ request }) => {
    if (policyId) {
      await request.delete(`${domainsUrl()}/${policyId}`, { headers: auth() });
    }
  });

  test('TC-07 Thêm domain sai định dạng trả 400 INVALID_DOMAIN', async ({ request }) => {
    const res = await request.post(domainsUrl(), { headers: auth(), data: { allowedDomain: 'abc' } });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('INVALID_DOMAIN');
  });

  test('TC-08 Thêm domain hợp lệ (có tiền tố https:// và @) được chuẩn hoá, trạng thái PENDING', async ({ request }) => {
    const res = await request.post(domainsUrl(), { headers: auth(), data: { allowedDomain: `https://${domain}/` } });
    expect(res.status()).toBe(201);
    const body = await res.json();
    policyId = body.id;
    expect(body.allowedDomain).toBe(domain);
    expect(body.status).toBe('PENDING');
    expect(body.verificationToken).toMatch(/^cx-shield-verify=[0-9a-f]{24}$/);
  });

  test('TC-09 Thêm trùng domain trả 409 DOMAIN_EXISTS', async ({ request }) => {
    const res = await request.post(domainsUrl(), { headers: auth(), data: { allowedDomain: `@${domain}` } });
    expect(res.status()).toBe(409);
    expect((await res.json()).code).toBe('DOMAIN_EXISTS');
  });

  test('TC-10 Xác minh khi chưa có bản ghi DNS TXT trả 400 DNS_TXT_NOT_FOUND', async ({ request }) => {
    const res = await request.post(`${domainsUrl()}/${policyId}/verify`, { headers: auth() });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('DNS_TXT_NOT_FOUND');
  });

  test('TC-11 Bật bắt buộc Google khi chưa có domain nào VERIFIED trả 400 NO_VERIFIED_DOMAIN', async ({ request }) => {
    const res = await request.put(`/api/v1/businesses/${BUSINESS_ID}/security/sso-enforce`, {
      headers: auth(),
      data: { enforceSso: true },
    });
    expect(res.status()).toBe(400);
    expect((await res.json()).code).toBe('NO_VERIFIED_DOMAIN');
  });

  test('TC-12 Xoá domain trả 204 và không còn trong danh sách', async ({ request }) => {
    const del = await request.delete(`${domainsUrl()}/${policyId}`, { headers: auth() });
    expect(del.status()).toBe(204);
    const list = await (await request.get(domainsUrl(), { headers: auth() })).json();
    expect(list.domains.some((d) => d.id === policyId)).toBe(false);
    policyId = undefined;
  });
});
