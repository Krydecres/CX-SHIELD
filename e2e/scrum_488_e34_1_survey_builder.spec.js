// SCRUM-488 / SCRUM-518 — Kiểm thử tự động [E34.1] Trình tạo khảo sát nhiều câu hỏi (story SCRUM-472, task code SCRUM-488, màn D6-07 & M6-01)
const { test, expect } = require('@playwright/test');

const { OWNER_TOKEN, CS_TOKEN, OUTSIDER_TOKEN, BUSINESS_ID } = process.env;
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const tplUrl = (b, sub = '') => `/api/v1/businesses/${b}/survey-templates${sub}`;
const pubUrl = (id, sub = '') => `/api/v1/public/survey-forms/${id}${sub}`;

test.describe('SCRUM-488 [E34.1] Trình tạo khảo sát — Nhóm A (CI smoke)', () => {
  test('TC-01 GET danh sách khảo sát không token trả 401', async ({ request }) => {
    expect((await request.get(tplUrl(FAKE))).status()).toBe(401);
  });
  test('TC-02 POST tạo từ mẫu ngành không token trả 401', async ({ request }) => {
    expect((await request.post(tplUrl(FAKE, '/from-preset?industry=FNB'))).status()).toBe(401);
  });
  test('TC-03 JWT giả mạo trả 401', async ({ request }) => {
    expect((await request.get(tplUrl(FAKE, '/presets'), { headers: bearer('abc.def.ghi') })).status()).toBe(401);
  });
  test('TC-04 Public GET form với UUID không tồn tại trả 404', async ({ request }) => {
    expect((await request.get(pubUrl(FAKE))).status()).toBe(404);
  });
  test('TC-05 Public POST submit với UUID không tồn tại trả 404', async ({ request }) => {
    const res = await request.post(pubUrl(FAKE, '/submit'), { data: { npsScore: 9, answers: [] } });
    expect(res.status()).toBe(404);
  });
});

test.describe('SCRUM-488 [E34.1] Trình tạo khảo sát — Nhóm B (Supabase thật)', () => {
  test.skip(!OWNER_TOKEN || !BUSINESS_ID, 'Cần OWNER_TOKEN và BUSINESS_ID');

  test('TC-06 Lấy 4 mẫu ngành, tạo từ mẫu FNB, mở & nộp M6-01 kèm NPS 0-10 (ẩn câu điều kiện) rồi xóa mẫu', async ({ request }) => {
    const preRes = await request.get(tplUrl(BUSINESS_ID, '/presets'), { headers: bearer(OWNER_TOKEN) });
    expect(preRes.status()).toBe(200);
    const presets = await preRes.json();
    expect(presets.length).toBeGreaterThanOrEqual(4);

    const createRes = await request.post(tplUrl(BUSINESS_ID, '/from-preset?industry=FNB'), {
      headers: bearer(OWNER_TOKEN),
    });
    expect(createRes.status()).toBe(201);
    const tpl = await createRes.json();
    try {
      const pubGet = await request.get(pubUrl(tpl.id));
      expect(pubGet.status()).toBe(200);
      const form = await pubGet.json();
      expect(form.questions.length).toBeGreaterThanOrEqual(4);

      // Trả lời các câu bắt buộc không có điều kiện (chọn 5 điểm ở câu RATING_SCALE nên câu điều kiện LTE 3 bị ẩn & không bắt buộc!)
      const answers = form.questions
        .filter((q) => !q.conditionQuestionOrder && q.required)
        .map((q) => {
          if (q.questionType === 'SINGLE_CHOICE') {
            return { questionId: q.id, questionOrder: q.sortOrder, selectedOptions: [q.options[0]] };
          }
          if (q.questionType === 'MULTI_CHOICE') {
            return { questionId: q.id, questionOrder: q.sortOrder, selectedOptions: [q.options[0]] };
          }
          if (q.questionType === 'RATING_SCALE') {
            return { questionId: q.id, questionOrder: q.sortOrder, scaleValue: q.scaleMax || 5 };
          }
          return { questionId: q.id, questionOrder: q.sortOrder, textValue: 'Rất hài lòng' };
        });

      const subRes = await request.post(pubUrl(tpl.id, '/submit'), {
        data: { npsScore: 9, respondentName: 'Khách QA E34.1', respondentPhone: '0988018341', answers },
      });
      expect(subRes.status()).toBe(201);
      const subBody = await subRes.json();
      expect(subBody.npsScore).toBe(9);
      expect(subBody.npsGroup).toBe('PROMOTER');
    } finally {
      await request.delete(tplUrl(BUSINESS_ID, `/${tpl.id}`), { headers: bearer(OWNER_TOKEN) });
    }
  });

  test('TC-07 Validation 422 khi câu trắc nghiệm < 2 lựa chọn', async ({ request }) => {
    const badChoice = await request.post(tplUrl(BUSINESS_ID), {
      headers: bearer(OWNER_TOKEN),
      data: {
        title: 'Khảo sát lỗi lựa chọn',
        industry: 'FNB',
        npsEnabled: true,
        active: true,
        questions: [
          {
            sortOrder: 1,
            questionText: 'Chọn 1 mục',
            questionType: 'SINGLE_CHOICE',
            required: true,
            options: ['Chỉ 1 mục'],
          },
        ],
      },
    });
    expect([400, 422]).toContain(badChoice.status());
  });

  test('TC-08 RBAC: Thu ngân chỉ xem được danh sách (200), bị chặn tạo/xóa (403); Outsider bị chặn (403)', async ({ request }) => {
    if (CS_TOKEN) {
      const list = await request.get(tplUrl(BUSINESS_ID), { headers: bearer(CS_TOKEN) });
      expect(list.status()).toBe(200);
      expect((await list.json()).canManage).toBe(false);
      expect((await request.post(tplUrl(BUSINESS_ID, '/from-preset?industry=SPA'), { headers: bearer(CS_TOKEN) })).status()).toBe(403);
    }
    if (OUTSIDER_TOKEN) {
      expect((await request.get(tplUrl(BUSINESS_ID), { headers: bearer(OUTSIDER_TOKEN) })).status()).toBe(403);
    }
  });
});
