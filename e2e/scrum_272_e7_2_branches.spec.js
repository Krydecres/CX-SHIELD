// SCRUM-352 — Kiểm thử tự động [E7.2] Quản lý chi nhánh (story SCRUM-141, task code SCRUM-272, màn D3-03)
// Chạy: npx playwright test e2e/scrum_272_e7_2_branches.spec.js
//
// Nhóm A không cần tài khoản (chạy trong CI, backend profile smoke).
// Nhóm B cần backend nối CSDL và các biến môi trường (tài khoản thử, KHÔNG dùng tài khoản thật):
//   OWNER_TOKEN, BM_TOKEN, CS_TOKEN   JWT của Chủ cơ sở / Quản lý chi nhánh (gán BRANCH_ID) / Thu ngân (gán BRANCH2_ID)
//   BUSINESS_ID, BRANCH_ID, BRANCH2_ID

const { test, expect } = require('@playwright/test');

const { OWNER_TOKEN, BM_TOKEN, CS_TOKEN, BUSINESS_ID, BRANCH_ID, BRANCH2_ID } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const base = (biz) => `/api/v1/businesses/${biz}/branches`;

test.describe('SCRUM-272 [E7.2] Chi nhánh — không cần tài khoản', () => {
  test('TC-01 Thêm chi nhánh khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.post(base(FAKE), { data: { code: 'CN09', name: 'X' } })).status()).toBe(401);
  });

  test('TC-02 Sửa chi nhánh khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    expect((await request.put(`${base(FAKE)}/${FAKE}`, { data: { code: 'CN09', name: 'X' } })).status()).toBe(401);
  });

  test('TC-03 JWT giả bị từ chối 401', async ({ request }) => {
    const res = await request.post(base(FAKE), { headers: bearer('abc.def.ghi'), data: { code: 'CN09', name: 'X' } });
    expect(res.status()).toBe(401);
  });
});

test.describe('SCRUM-272 [E7.2] Chi nhánh — có tài khoản', () => {
  test.skip(!OWNER_TOKEN || !BUSINESS_ID, 'Cần OWNER_TOKEN và BUSINESS_ID');

  test('TC-04 Dữ liệu sai (mã 1 ký tự, thiếu tên, hotline sai) trả 400 kèm lỗi từng ô', async ({ request }) => {
    const res = await request.post(base(BUSINESS_ID), {
      headers: bearer(OWNER_TOKEN), data: { code: 'C', name: '', hotline: '123' },
    });
    expect(res.status()).toBe(400);
    const body = await res.json();
    expect(Object.keys(body.fieldErrors)).toEqual(expect.arrayContaining(['code', 'name', 'hotline']));
  });

  test('TC-05 Trùng mã (khác hoa thường) trả 409 DUPLICATE_BRANCH_CODE', async ({ request }) => {
    const list = await (await request.get(base(BUSINESS_ID), { headers: bearer(OWNER_TOKEN) })).json();
    const res = await request.post(base(BUSINESS_ID), {
      headers: bearer(OWNER_TOKEN), data: { code: list[0].code.toLowerCase(), name: 'Trùng mã' },
    });
    expect(res.status()).toBe(409);
    expect((await res.json()).code).toBe('DUPLICATE_BRANCH_CODE');
  });

  test('TC-06 Quản lý chi nhánh không được thêm chi nhánh (403)', async ({ request }) => {
    test.skip(!BM_TOKEN, 'Cần BM_TOKEN');
    const res = await request.post(base(BUSINESS_ID), { headers: bearer(BM_TOKEN), data: { code: 'CN99', name: 'BM tạo' } });
    expect(res.status()).toBe(403);
  });

  test('TC-07 Quản lý chỉ thấy và sửa được chi nhánh được giao', async ({ request }) => {
    test.skip(!BM_TOKEN || !BRANCH_ID || !BRANCH2_ID, 'Cần BM_TOKEN, BRANCH_ID, BRANCH2_ID');
    const list = await (await request.get(base(BUSINESS_ID), { headers: bearer(BM_TOKEN) })).json();
    expect(list.map((b) => b.id)).toEqual([BRANCH_ID]);
    const other = await request.put(`${base(BUSINESS_ID)}/${BRANCH2_ID}`, {
      headers: bearer(BM_TOKEN), data: { code: 'CN02', name: 'Sửa trái phép' },
    });
    expect(other.status()).toBe(404);
  });

  test('TC-08 Thu ngân không được sửa chi nhánh (403)', async ({ request }) => {
    test.skip(!CS_TOKEN || !BRANCH2_ID, 'Cần CS_TOKEN, BRANCH2_ID');
    const res = await request.put(`${base(BUSINESS_ID)}/${BRANCH2_ID}`, {
      headers: bearer(CS_TOKEN), data: { code: 'CN02', name: 'Thu ngân sửa' },
    });
    expect(res.status()).toBe(403);
  });
});
