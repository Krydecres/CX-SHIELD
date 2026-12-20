# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: scrum_399_e26_2_urgent_alert.spec.js >> SCRUM-399 (qa-bb) X4-03 E26.2 — urgent alerts API black box >> TC-03: Body chỉ 6 field editable (thiếu smsConfigured/voiceConfigured) -> 200 (BUG-399-02: hiện 400)
- Location: e2e\scrum_399_e26_2_urgent_alert.spec.js:135:3

# Error details

```
Error: expect(received).toBe(expected) // Object.is equality

Expected: 200
Received: 400
```

# Test source

```ts
  48  |   return res;
  49  | }
  50  | 
  51  | async function putSettings(body) {
  52  |   return fetch(`${BASE}/settings`, {
  53  |     method: 'PUT',
  54  |     headers: { ...headers(), 'Content-Type': 'application/json' },
  55  |     body: JSON.stringify(body),
  56  |   });
  57  | }
  58  | 
  59  | async function getSettings() {
  60  |   const res = await fetch(`${BASE}/settings`, { headers: headers() });
  61  |   return res;
  62  | }
  63  | 
  64  | async function ensureStaff() {
  65  |   if (!EMAIL || !PASS) throw new Error('Cần TEST_EMAIL/TEST_PASS (tài khoản quản lý)');
  66  |   token = await login(EMAIL, PASS);
  67  |   const reg = await fetch(`${API_URL}/api/v1/public/auth/register`, {
  68  |     method: 'POST',
  69  |     headers: { 'Content-Type': 'application/json' },
  70  |     body: JSON.stringify({ email: STAFF_EMAIL, password: STAFF_PASS, fullName: 'QA Staff 399' }),
  71  |   });
  72  |   if (reg.status === 409) {
  73  |     // Tài khoản đã tạo ở lần chạy trước.
  74  |   } else {
  75  |     expect(reg.status, `register staff ${STAFF_EMAIL}`).toBe(201);
  76  |   }
  77  |   staffToken = await login(STAFF_EMAIL, STAFF_PASS);
  78  |   const add = await fetch(`${API_URL}/api/v1/businesses/${BUSINESS_ID}/staff`, {
  79  |     method: 'POST',
  80  |     headers: { ...headers(), 'Content-Type': 'application/json' },
  81  |     body: JSON.stringify({ email: STAFF_EMAIL, role: 'CS_STAFF', branchIds: [BRANCH_ID], staffCode: STAFF_CODE }),
  82  |   });
  83  |   expect([201, 409], `add staff ${STAFF_EMAIL}`).toContain(add.status);
  84  |   return staffToken;
  85  | }
  86  | 
  87  | test.describe('SCRUM-399 (qa-bb) X4-03 E26.2 — urgent alerts API black box', () => {
  88  |   test.beforeAll(async ({ request }) => {
  89  |     if (!EMAIL || !PASS) throw new Error('Cần TEST_EMAIL/TEST_PASS');
  90  |     token = await login(EMAIL, PASS);
  91  |     const res = await getSettings();
  92  |     originalSettings = await res.json();
  93  |   });
  94  | 
  95  |   test.afterAll(async () => {
  96  |     if (!token || !originalSettings) return;
  97  |     await putSettings(fullPayload({
  98  |       enabled: originalSettings.enabled,
  99  |       phones: originalSettings.phones,
  100 |       smsFlash: originalSettings.smsFlash,
  101 |       voiceCall: originalSettings.voiceCall,
  102 |       onUrgentCallback: originalSettings.onUrgentCallback,
  103 |       onCrisis: originalSettings.onCrisis,
  104 |       smsConfigured: originalSettings.smsConfigured,
  105 |       voiceConfigured: originalSettings.voiceConfigured,
  106 |     }));
  107 |   });
  108 | 
  109 |   test('TC-01: GET settings và GET danh sách cảnh báo trả 200', async () => {
  110 |     const settings = await getSettings();
  111 |     expect(settings.status).toBe(200);
  112 |     const body = await settings.json();
  113 |     expect(body).toHaveProperty('enabled');
  114 |     expect(body).toHaveProperty('phones');
  115 | 
  116 |     const list = await fetch(`${BASE}?openOnly=true&days=7`, { headers: headers() });
  117 |     expect(list.status).toBe(200);
  118 |     expect(Array.isArray(await list.json())).toBe(true);
  119 |   });
  120 | 
  121 |   test('TC-02: PUT settings đủ 8 field -> 200 và đọc lại đúng (khôi phục sau)', async () => {
  122 |     const put = await putSettings(fullPayload());
  123 |     expect(put.status).toBe(200);
  124 |     const saved = await put.json();
  125 |     expect(saved.enabled).toBe(true);
  126 |     expect(saved.phones).toContain('0901234567');
  127 | 
  128 |     const read = await getSettings();
  129 |     expect(read.status).toBe(200);
  130 |     const body = await read.json();
  131 |     expect(body.enabled).toBe(true);
  132 |     expect(body.phones).toContain('0901234567');
  133 |   });
  134 | 
  135 |   test('TC-03: Body chỉ 6 field editable (thiếu smsConfigured/voiceConfigured) -> 200 (BUG-399-02: hiện 400)', async () => {
  136 |     const res = await fetch(`${BASE}/settings`, {
  137 |       method: 'PUT',
  138 |       headers: { ...headers(), 'Content-Type': 'application/json' },
  139 |       body: JSON.stringify({
  140 |         enabled: true,
  141 |         phones: ['0901234567'],
  142 |         smsFlash: true,
  143 |         voiceCall: false,
  144 |         onUrgentCallback: true,
  145 |         onCrisis: true,
  146 |       }),
  147 |     });
> 148 |     expect(res.status).toBe(200);
      |                        ^ Error: expect(received).toBe(expected) // Object.is equality
  149 |     const body = await res.json();
  150 |     expect(body.enabled).toBe(true);
  151 |     expect(body.phones).toContain('0901234567');
  152 |   });
  153 | 
  154 |   test('TC-04: Gửi thử khi đã cấu hình -> 200 kèm kết quả SENT/FAILED', async () => {
  155 |     const enable = await putSettings(fullPayload());
  156 |     expect(enable.status).toBe(200);
  157 | 
  158 |     const res = await fetch(`${BASE}/settings/test`, { method: 'POST', headers: headers() });
  159 |     expect(res.status).toBe(200);
  160 |     const deliveries = await res.json();
  161 |     expect(Array.isArray(deliveries)).toBe(true);
  162 |     expect(deliveries.length).toBeGreaterThan(0);
  163 |     for (const d of deliveries) {
  164 |       expect(d).toHaveProperty('channel');
  165 |       expect(d).toHaveProperty('recipient');
  166 |       expect(d).toHaveProperty('sent');
  167 |       expect(d).toHaveProperty('error');
  168 |     }
  169 |     // Môi trường hiện chưa cấu hình SMS provider -> sent:false kèm error rõ ràng.
  170 |     const failed = deliveries.find((d) => d.sent === false);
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
```