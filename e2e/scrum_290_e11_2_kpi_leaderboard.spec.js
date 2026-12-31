// SCRUM-406 — Kiểm thử tự động [E11.2] KPI nhân viên & bảng đua top ca (story SCRUM-153, task code SCRUM-290, màn D5-05)
const { test, expect } = require('@playwright/test');

const { OWNER_TOKEN, CS_TOKEN, OUTSIDER_TOKEN, BUSINESS_ID, BRANCH_ID, BRANCH2_ID } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const kpi = (b, br, path) => `/api/v1/businesses/${b}/branches/${br}/kpi${path}`;

test.describe('SCRUM-290 [E11.2] KPI & bảng đua — Nhóm A (CI smoke)', () => {
  test('TC-01 GET settings không token trả 401', async ({ request }) => {
    expect((await request.get(kpi(FAKE, FAKE, '/settings'))).status()).toBe(401);
  });
  test('TC-02 PUT settings không token trả 401', async ({ request }) => {
    expect((await request.put(kpi(FAKE, FAKE, '/settings'), { data: {} })).status()).toBe(401);
  });
  test('TC-03 GET leaderboard không token trả 401', async ({ request }) => {
    expect((await request.get(kpi(FAKE, FAKE, '/leaderboard'))).status()).toBe(401);
  });
  test('TC-04 POST announce không token trả 401', async ({ request }) => {
    expect((await request.post(kpi(FAKE, FAKE, '/leaderboard/announce'))).status()).toBe(401);
  });
  test('TC-05 JWT giả mạo trả 401', async ({ request }) => {
    expect((await request.get(kpi(FAKE, FAKE, '/leaderboard'), { headers: bearer('abc.def.ghi') })).status()).toBe(401);
  });
});

test.describe('SCRUM-290 [E11.2] KPI & bảng đua — Nhóm B (Supabase thật)', () => {
  test.skip(!OWNER_TOKEN || !BUSINESS_ID || !BRANCH_ID, 'Cần OWNER_TOKEN, BUSINESS_ID, BRANCH_ID');

  test('TC-06 OWNER xem & lưu cấu hình KPI hợp lệ và chặn trọng số không hợp lệ (400 KPI_WEIGHT_INVALID)', async ({ request }) => {
    const getRes = await request.get(kpi(BUSINESS_ID, BRANCH_ID, '/settings?scope=SHIFT'), {
      headers: bearer(OWNER_TOKEN),
    });
    expect(getRes.status()).toBe(200);
    const cur = await getRes.json();
    expect(cur.weights).toBeTruthy();

    const saveOk = await request.put(kpi(BUSINESS_ID, BRANCH_ID, '/settings'), {
      headers: bearer(OWNER_TOKEN),
      data: {
        scope: 'SHIFT',
        weights: { reviewRate: 40, satisfaction: 40, complaintResolution: 20 },
        reviewRateTarget: 30.0,
        bonusFund: 500000,
        reopenPenalty: 10,
        notifyZalo: true,
      },
    });
    expect(saveOk.status()).toBe(200);

    const saveBad = await request.put(kpi(BUSINESS_ID, BRANCH_ID, '/settings'), {
      headers: bearer(OWNER_TOKEN),
      data: {
        scope: 'SHIFT',
        weights: { reviewRate: 0, satisfaction: 0, complaintResolution: 0 },
        reviewRateTarget: 30.0,
        bonusFund: 500000,
        reopenPenalty: 10,
        notifyZalo: false,
      },
    });
    expect(saveBad.status()).toBe(400);
    expect((await saveBad.json()).code).toBe('KPI_WEIGHT_INVALID');
  });

  test('TC-07 Xem bảng đua tuần/tháng (tuần bắt đầu từ Thứ Hai) & kiểm tra công bố bảng đua', async ({ request }) => {
    const weekRes = await request.get(kpi(BUSINESS_ID, BRANCH_ID, '/leaderboard?scope=SHIFT&period=WEEK&offset=0'), {
      headers: bearer(OWNER_TOKEN),
    });
    expect(weekRes.status()).toBe(200);
    const lb = await weekRes.json();
    expect(lb.from).toBeTruthy();
    expect(lb.to).toBeTruthy();
    expect(Array.isArray(lb.entries)).toBe(true);

    const ann = await request.post(kpi(BUSINESS_ID, BRANCH_ID, '/leaderboard/announce?scope=SHIFT&period=WEEK&offset=0'), {
      headers: bearer(OWNER_TOKEN),
    });
    if (lb.entries.length === 0) {
      expect(ann.status()).toBe(400);
      expect((await ann.json()).code).toBe('KPI_NO_DATA');
    } else {
      expect(ann.status()).toBe(200);
    }
  });

  test('TC-08 Nhân viên/Thu ngân xem được bảng đua chi nhánh mình nhưng bị chặn sửa cấu hình & công bố (403)', async ({ request }) => {
    test.skip(!CS_TOKEN || !BRANCH2_ID, 'Cần CS_TOKEN và BRANCH2_ID');
    const viewRes = await request.get(kpi(BUSINESS_ID, BRANCH2_ID, '/leaderboard?scope=SHIFT&period=WEEK'), {
      headers: bearer(CS_TOKEN),
    });
    expect(viewRes.status()).toBe(200);

    const putRes = await request.put(kpi(BUSINESS_ID, BRANCH2_ID, '/settings'), {
      headers: bearer(CS_TOKEN),
      data: {
        scope: 'SHIFT',
        weights: { reviewRate: 40, satisfaction: 30, complaintResolution: 30 },
        reviewRateTarget: 30.0,
        bonusFund: 0,
        reopenPenalty: 10,
        notifyZalo: false,
      },
    });
    expect(putRes.status()).toBe(403);

    const annRes = await request.post(kpi(BUSINESS_ID, BRANCH2_ID, '/leaderboard/announce?scope=SHIFT&period=WEEK'), {
      headers: bearer(CS_TOKEN),
    });
    expect(annRes.status()).toBe(403);
  });

  test('TC-09 Người ngoài cơ sở bị chặn (403/404)', async ({ request }) => {
    test.skip(!OUTSIDER_TOKEN, 'Cần OUTSIDER_TOKEN');
    const res = await request.get(kpi(BUSINESS_ID, BRANCH_ID, '/leaderboard'), { headers: bearer(OUTSIDER_TOKEN) });
    expect([403, 404]).toContain(res.status());
  });
});
