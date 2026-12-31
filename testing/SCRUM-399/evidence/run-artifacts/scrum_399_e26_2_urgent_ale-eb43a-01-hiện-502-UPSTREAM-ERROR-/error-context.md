# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: scrum_399_e26_2_urgent_alert.spec.js >> SCRUM-399 (qa-bb) X4-03 E26.2 — urgent alerts API black box >> TC-11: ACK cảnh báo -> 204 (BUG-399-01: hiện 502 UPSTREAM_ERROR)
- Location: e2e\scrum_399_e26_2_urgent_alert.spec.js:248:3

# Error details

```
Error: expect(received).toBe(expected) // Object.is equality

Expected: 204
Received: 502
```

# Test source

```ts
  171 |     if (failed) expect(failed.error).toMatch(/SMS_API_URL|SMS_API_KEY|provider/i);
  172 |   });
  173 | 
  174 |   test('TC-05: Số điện thoại sai định dạng -> 400 URGENT_PHONE_INVALID', async () => {
  175 |     for (const phone of ['abc', '090123456', '09012345678']) {
  176 |       const res = await putSettings(fullPayload({ phones: [phone] }));
  177 |       expect(res.status, `phone ${phone}`).toBe(400);
  178 |       expect((await res.json()).code).toBe('URGENT_PHONE_INVALID');
  179 |     }
  180 |   });
  181 | 
  182 |   test('TC-06: Bỏ trống số điện thoại khi bật -> 400 URGENT_PHONE_REQUIRED', async () => {
  183 |     const res = await putSettings(fullPayload({ phones: [] }));
  184 |     expect(res.status).toBe(400);
  185 |     expect((await res.json()).code).toBe('URGENT_PHONE_REQUIRED');
  186 |   });
  187 | 
  188 |   test('TC-07: Không chọn kênh gửi -> 400 URGENT_CHANNEL_REQUIRED', async () => {
  189 |     const res = await putSettings(fullPayload({ smsFlash: false, voiceCall: false }));
  190 |     expect(res.status).toBe(400);
  191 |     expect((await res.json()).code).toBe('URGENT_CHANNEL_REQUIRED');
  192 |   });
  193 | 
  194 |   test('TC-08: 6 số -> 400 URGENT_PHONE_LIMIT; 5 số -> 200 (biên)', async () => {
  195 |     const six = await putSettings(fullPayload({
  196 |       phones: ['0901234567', '0901234568', '0901234569', '0901234570', '0901234571', '0901234572'],
  197 |     }));
  198 |     expect(six.status).toBe(400);
  199 |     expect((await six.json()).code).toBe('URGENT_PHONE_LIMIT');
  200 | 
  201 |     const five = await putSettings(fullPayload({
  202 |       phones: ['0901234567', '0901234568', '0901234569', '0901234570', '0901234571'],
  203 |     }));
  204 |     expect(five.status).toBe(200);
  205 |     expect((await five.json()).phones).toHaveLength(5);
  206 |   });
  207 | 
  208 |   test('TC-09: CS_STAFF không cấu hình được -> 403 DENIED', async () => {
  209 |     await ensureStaff();
  210 |     const res = await fetch(`${BASE}/settings`, {
  211 |       method: 'PUT',
  212 |       headers: { Authorization: `Bearer ${staffToken}`, 'Content-Type': 'application/json' },
  213 |       body: JSON.stringify(fullPayload()),
  214 |     });
  215 |     expect(res.status).toBe(403);
  216 |     expect((await res.json()).message).toContain('Chỉ Chủ cơ sở hoặc Quản lý chi nhánh');
  217 |   });
  218 | 
  219 |   test('TC-10: Tạo góp ý urgent -> cảnh báo xuất hiện có gửi/thất bại', async () => {
  220 |     if (!RESPONSE_ID) throw new Error('Cần RESPONSE_ID (mã kết quả khảo sát) để tạo góp ý urgent');
  221 |     const body = {
  222 |       responseId: RESPONSE_ID,
  223 |       commentText: `QA urgent callback SCRUM-399 ${Date.now()}`,
  224 |       customerPhone: '0905050600',
  225 |       consentToContact: true,
  226 |       urgentCallback: true,
  227 |       topicIds: [],
  228 |     };
  229 |     const created = await fetch(`${API_URL}/api/v1/feedbacks`, {
  230 |       method: 'POST',
  231 |       headers: { ...headers(), 'Content-Type': 'application/json' },
  232 |       body: JSON.stringify(body),
  233 |     });
  234 |     expect(created.status).toBe(200);
  235 |     const createdBody = await created.json();
  236 |     const feedbackId = createdBody.data?.feedbackId;
  237 |     expect(feedbackId).toBeTruthy();
  238 | 
  239 |     const list = await fetch(`${BASE}?openOnly=false&days=7`, { headers: headers() });
  240 |     expect(list.status).toBe(200);
  241 |     const alerts = await list.json();
  242 |     const alert = alerts.find((a) => a.feedbackId === feedbackId);
  243 |     expect(alert).toBeTruthy();
  244 |     expect(alert.sentCount + alert.failedCount).toBeGreaterThan(0);
  245 |     expect(alert.customerPhone).toBe('0905050600');
  246 |   });
  247 | 
  248 |   test('TC-11: ACK cảnh báo -> 204 (BUG-399-01: hiện 502 UPSTREAM_ERROR)', async () => {
  249 |     if (!RESPONSE_ID) throw new Error('Cần RESPONSE_ID (mã kết quả khảo sát) để tạo góp ý urgent');
  250 |     const body = {
  251 |       responseId: RESPONSE_ID,
  252 |       commentText: `QA urgent ack SCRUM-399 ${Date.now()}`,
  253 |       customerPhone: '0905050600',
  254 |       consentToContact: true,
  255 |       urgentCallback: true,
  256 |       topicIds: [],
  257 |     };
  258 |     const created = await fetch(`${API_URL}/api/v1/feedbacks`, {
  259 |       method: 'POST',
  260 |       headers: { ...headers(), 'Content-Type': 'application/json' },
  261 |       body: JSON.stringify(body),
  262 |     });
  263 |     expect(created.status).toBe(200);
  264 |     const feedbackId = (await created.json()).data.feedbackId;
  265 | 
  266 |     const ack = await fetch(`${BASE}/${feedbackId}/acknowledge`, {
  267 |       method: 'POST',
  268 |       headers: { ...headers(), 'Content-Type': 'application/json' },
  269 |       body: JSON.stringify({ note: 'QA da xu ly' }),
  270 |     });
> 271 |     expect(ack.status).toBe(204);
      |                        ^ Error: expect(received).toBe(expected) // Object.is equality
  272 | 
  273 |     const list = await fetch(`${BASE}?openOnly=false&days=7`, { headers: headers() });
  274 |     const alerts = await list.json();
  275 |     const alert = alerts.find((a) => a.feedbackId === feedbackId);
  276 |     expect(alert).toBeTruthy();
  277 |     expect(alert.acknowledgedAt).toBeTruthy();
  278 |   });
  279 | });
```