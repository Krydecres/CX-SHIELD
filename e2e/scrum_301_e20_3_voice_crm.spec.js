// SCRUM-439 — Kiểm thử tự động [E20.3] Lưu file ghi âm trong hồ sơ khiếu nại CRM (story SCRUM-171, task code SCRUM-301, màn D4-04/D4-05)
const { test, expect, request: pwRequest } = require('@playwright/test');

const { OWNER_TOKEN, CS_TOKEN, OUTSIDER_TOKEN, BRANCH_ID, BRANCH2_ID, FEEDBACK_ID } = process.env;
const API_BASE_URL = process.env.API_BASE_URL || 'http://localhost:8080';
const FAKE = '00000000-0000-0000-0000-000000000001';
const bearer = (t) => ({ Authorization: `Bearer ${t}` });
const voiceUrl = (br, fb) => `/api/v1/branches/${br}/complaints/${fb}/voice`;

// Ghi đè extraHTTPHeaders rỗng để upload multipart/form-data không bị ép Content-Type: application/json từ playwright.config.js
test.use({ extraHTTPHeaders: {} });

test.describe('SCRUM-301 [E20.3] Quản lý tệp ghi âm CRM — Nhóm A (CI smoke)', () => {
  test('TC-01 POST đính kèm file ghi âm không token trả 401', async ({ request }) => {
    expect((await request.post(voiceUrl(FAKE, FAKE))).status()).toBe(401);
  });
  test('TC-02 DELETE gỡ file ghi âm không token trả 401', async ({ request }) => {
    expect((await request.delete(voiceUrl(FAKE, FAKE))).status()).toBe(401);
  });
  test('TC-03 GET tải file ghi âm không token trả 401', async ({ request }) => {
    expect((await request.get(`${voiceUrl(FAKE, FAKE)}/download`)).status()).toBe(401);
  });
  test('TC-04 JWT giả mạo trả 401', async ({ request }) => {
    expect((await request.delete(voiceUrl(FAKE, FAKE), { headers: bearer('abc.def.ghi') })).status()).toBe(401);
  });
  test('TC-05 Authorization Bearer rỗng trả 401', async ({ request }) => {
    expect((await request.get(`${voiceUrl(FAKE, FAKE)}/download`, { headers: { Authorization: 'Bearer ' } })).status()).toBe(401);
  });
});

test.describe('SCRUM-301 [E20.3] Quản lý tệp ghi âm CRM — Nhóm B (Supabase thật)', () => {
  test.skip(!OWNER_TOKEN || !BRANCH_ID || !FEEDBACK_ID, 'Cần OWNER_TOKEN, BRANCH_ID, FEEDBACK_ID');

  test('TC-06 OWNER đính kèm file audio hợp lệ, tải xuống an toàn và gỡ tệp thành công', async () => {
    const mp = await pwRequest.newContext({ baseURL: API_BASE_URL });
    try {
      const fakeWav = Buffer.from('RIFF$\x00\x00\x00WAVEfmt \x10\x00\x00\x00\x01\x00\x01\x00@\x1f\x00\x00\x80>\x00\x00\x02\x00\x10\x00data\x00\x00\x00\x00', 'binary');
      const up = await mp.post(voiceUrl(BRANCH_ID, FEEDBACK_ID), {
        headers: bearer(OWNER_TOKEN),
        multipart: {
          file: { name: 'qa-evidence.wav', mimeType: 'audio/wav', buffer: fakeWav },
          durationSeconds: '12',
          transcriptText: 'Khách phản ánh đợi món lâu 20 phút',
        },
      });
      // Ghi nhận rõ nếu đang bị chặn 502 bởi thiếu bảng compensation_requests (SCRUM-300)
      expect(up.status()).toBe(200);
      const upBody = await up.json();
      expect(upBody.voiceRecordUrl).toContain('/uploads/voices/');
      expect(upBody.voiceDurationSeconds).toBe(12);

      const dl = await mp.get(`${voiceUrl(BRANCH_ID, FEEDBACK_ID)}/download`, {
        headers: bearer(OWNER_TOKEN),
      });
      expect(dl.status()).toBe(200);
      expect(dl.headers()['x-content-type-options']).toBe('nosniff');

      const del = await mp.delete(voiceUrl(BRANCH_ID, FEEDBACK_ID), {
        headers: bearer(OWNER_TOKEN),
      });
      expect(del.status()).toBe(200);
      expect((await del.json()).voiceRecordUrl).toBeNull();
    } finally {
      await mp.dispose();
    }
  });

  test('TC-07 Từ chối file sai định dạng (.txt) và thời lượng âm', async () => {
    const mp = await pwRequest.newContext({ baseURL: API_BASE_URL });
    try {
      const badMime = await mp.post(voiceUrl(BRANCH_ID, FEEDBACK_ID), {
        headers: bearer(OWNER_TOKEN),
        multipart: {
          file: { name: 'malicious.txt', mimeType: 'text/plain', buffer: Buffer.from('not audio') },
          durationSeconds: '5',
        },
      });
      expect([400, 415, 422]).toContain(badMime.status());

      const negDur = await mp.post(voiceUrl(BRANCH_ID, FEEDBACK_ID), {
        headers: bearer(OWNER_TOKEN),
        multipart: {
          file: { name: 'qa.wav', mimeType: 'audio/wav', buffer: Buffer.from('RIFF0000WAVE') },
          durationSeconds: '-5',
        },
      });
      expect([400, 422]).toContain(negDur.status());
    } finally {
      await mp.dispose();
    }
  });

  test('TC-08 Thu ngân/Nhân viên và người ngoài bị chặn đính kèm/gỡ file (403/404)', async ({ request }) => {
    if (CS_TOKEN) {
      const csRes = await request.delete(voiceUrl(BRANCH_ID, FEEDBACK_ID), { headers: bearer(CS_TOKEN) });
      expect([403, 404]).toContain(csRes.status());
    }
    if (OUTSIDER_TOKEN) {
      const outRes = await request.delete(voiceUrl(BRANCH_ID, FEEDBACK_ID), { headers: bearer(OUTSIDER_TOKEN) });
      expect([403, 404]).toContain(outRes.status());
    }
    if (BRANCH2_ID) {
      const wrongBranch = await request.get(`${voiceUrl(BRANCH2_ID, FEEDBACK_ID)}/download`, {
        headers: bearer(OWNER_TOKEN),
      });
      expect(wrongBranch.status()).toBe(404);
    }
  });
});
