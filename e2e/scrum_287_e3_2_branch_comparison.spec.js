// SCRUM-397 — Kiểm thử tự động [E3.2] So sánh hiệu quả giữa các chi nhánh (story SCRUM-130, task code SCRUM-287, màn D5-02)
// Chạy: npx playwright test e2e/scrum_287_e3_2_branch_comparison.spec.js
//
// Nhóm A không cần tài khoản (chạy trong CI, backend profile smoke).
// Nhóm B cần backend nối CSDL Supabase thật và các biến môi trường (tài khoản THỬ, KHÔNG dùng tài khoản thật):
//   OWNER_TOKEN, BM_TOKEN, CS_TOKEN, OUTSIDER_TOKEN
//   BUSINESS_ID, BRANCH_ID (gán cho BM), BRANCH2_ID (gán cho CS)

const { test, expect } = require('@playwright/test');

const {
  OWNER_TOKEN,
  BM_TOKEN,
  CS_TOKEN,
  OUTSIDER_TOKEN,
  BUSINESS_ID,
  BRANCH_ID,
  BRANCH2_ID,
} = process.env;

const FAKE_BIZ = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const endpoint = (biz, query = '') =>
  `/api/v1/businesses/${biz}/branch-comparison${query ? `?${query}` : ''}`;

test.describe('SCRUM-287 [E3.2] So sánh chi nhánh — Nhóm A (không cần tài khoản / CI smoke)', () => {
  test('TC-01 Gọi API so sánh chi nhánh khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.get(endpoint(FAKE_BIZ));
    expect(res.status()).toBe(401);
  });

  test('TC-02 JWT sai chữ ký / giả mạo bị từ chối 401', async ({ request }) => {
    const res = await request.get(endpoint(FAKE_BIZ), {
      headers: bearer('abc.def.ghi'),
    });
    expect(res.status()).toBe(401);
  });

  test('TC-03 Header Authorization Bearer rỗng bị từ chối 401', async ({ request }) => {
    const res = await request.get(endpoint(FAKE_BIZ), {
      headers: { Authorization: 'Bearer ' },
    });
    expect(res.status()).toBe(401);
  });

  test('TC-04 Gọi POST không được hỗ trợ khi chưa đăng nhập bị từ chối 401', async ({ request }) => {
    const res = await request.post(endpoint(FAKE_BIZ), { data: {} });
    expect(res.status()).toBe(401);
  });

  test('TC-05 Tham số ngày sai định dạng khi chưa đăng nhập vẫn bị chặn 401 trước controller', async ({ request }) => {
    const res = await request.get(endpoint(FAKE_BIZ, 'from=not-a-date&to=2026-12-18'));
    expect(res.status()).toBe(401);
  });
});

test.describe('SCRUM-287 [E3.2] So sánh chi nhánh — Nhóm B (có tài khoản thử nối Supabase)', () => {
  test.skip(!OWNER_TOKEN || !BUSINESS_ID, 'Cần OWNER_TOKEN và BUSINESS_ID');

  test('TC-06 Chủ cơ sở lấy báo cáo mặc định 30 ngày thành công (200) và xếp hạng đúng', async ({ request }) => {
    const res = await request.get(endpoint(BUSINESS_ID), {
      headers: bearer(OWNER_TOKEN),
    });
    expect(res.status()).toBe(200);
    const body = await res.json();
    expect(body.from).toBeTruthy();
    expect(body.to).toBeTruthy();
    expect(body.totals).toBeTruthy();
    expect(Array.isArray(body.branches)).toBe(true);
    expect(body.branches.length).toBeGreaterThanOrEqual(1);

    // Kiểm tra thứ hạng 1..n và tổng scanCount khớp tổng từng chi nhánh
    body.branches.forEach((b, idx) => {
      expect(b.rank).toBe(idx + 1);
      expect(b.branchId).toBeTruthy();
      expect(typeof b.scanCount).toBe('number');
    });
    const sumScans = body.branches.reduce((acc, b) => acc + b.scanCount, 0);
    expect(body.totals.scanCount).toBe(sumScans);
  });

  test('TC-07 Khoảng ngày biên 366 ngày hợp lệ (200) và vượt quá 366 ngày bị từ chối (400)', async ({ request }) => {
    const okRes = await request.get(
      endpoint(BUSINESS_ID, 'from=2025-12-17&to=2026-12-18'),
      { headers: bearer(OWNER_TOKEN) },
    );
    expect(okRes.status()).toBe(200);

    const failRes = await request.get(
      endpoint(BUSINESS_ID, 'from=2025-12-16&to=2026-12-18'),
      { headers: bearer(OWNER_TOKEN) },
    );
    expect(failRes.status()).toBe(400);
    const err = await failRes.json();
    expect(err.code).toBe('INVALID_DATE_RANGE');
    expect(err.message).toContain('1 năm');
  });

  test('TC-08 Ngày bắt đầu sau ngày kết thúc (from > to) trả 400 INVALID_DATE_RANGE', async ({ request }) => {
    const res = await request.get(
      endpoint(BUSINESS_ID, 'from=2026-12-18&to=2026-12-01'),
      { headers: bearer(OWNER_TOKEN) },
    );
    expect(res.status()).toBe(400);
    const err = await res.json();
    expect(err.code).toBe('INVALID_DATE_RANGE');
    expect(err.message).toContain('Ngày bắt đầu');
  });

  test('TC-09 Tham số ngày sai định dạng ISO trả 400 BAD_REQUEST', async ({ request }) => {
    const res = await request.get(
      endpoint(BUSINESS_ID, 'from=18-12-2026&to=2026-12-18'),
      { headers: bearer(OWNER_TOKEN) },
    );
    expect(res.status()).toBe(400);
    const err = await res.json();
    expect(err.code).toBe('BAD_REQUEST');
  });

  test('TC-10 Cơ sở không tồn tại hoặc người ngoài cơ sở bị chặn 404 BUSINESS_NOT_FOUND', async ({ request }) => {
    const unknownRes = await request.get(endpoint(FAKE_BIZ), {
      headers: bearer(OWNER_TOKEN),
    });
    expect(unknownRes.status()).toBe(404);
    expect((await unknownRes.json()).code).toBe('BUSINESS_NOT_FOUND');

    if (OUTSIDER_TOKEN) {
      const outsiderRes = await request.get(endpoint(BUSINESS_ID), {
        headers: bearer(OUTSIDER_TOKEN),
      });
      expect(outsiderRes.status()).toBe(404);
      expect((await outsiderRes.json()).code).toBe('BUSINESS_NOT_FOUND');
    }
  });

  test('TC-11 Quản lý chi nhánh chỉ thấy đúng chi nhánh được gán qua RLS', async ({ request }) => {
    test.skip(!BM_TOKEN || !BRANCH_ID, 'Cần BM_TOKEN và BRANCH_ID');
    const res = await request.get(endpoint(BUSINESS_ID), {
      headers: bearer(BM_TOKEN),
    });
    expect(res.status()).toBe(200);
    const body = await res.json();
    const ids = body.branches.map((b) => b.branchId);
    expect(ids).toEqual([BRANCH_ID]);
    if (BRANCH2_ID) {
      expect(ids).not.toContain(BRANCH2_ID);
    }
  });

  test('TC-12 Thu ngân chỉ thấy chi nhánh của mình qua RLS', async ({ request }) => {
    test.skip(!CS_TOKEN || !BRANCH2_ID, 'Cần CS_TOKEN và BRANCH2_ID');
    const res = await request.get(endpoint(BUSINESS_ID), {
      headers: bearer(CS_TOKEN),
    });
    expect(res.status()).toBe(200);
    const body = await res.json();
    const ids = body.branches.map((b) => b.branchId);
    expect(ids).toEqual([BRANCH2_ID]);
    if (BRANCH_ID) {
      expect(ids).not.toContain(BRANCH_ID);
    }
  });
});
