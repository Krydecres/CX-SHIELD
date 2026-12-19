# Test Scripts — SCRUM-399: [E26.2] Kiểm thử chức năng cảnh báo khẩn (X4-03)

## 1. Playwright spec

File: `e2e/scrum_399_e26_2_urgent_alert.spec.js`
- 11 test cases, 0 skip
- Chạy bằng: `npx playwright test e2e/scrum_399_e26_2_urgent_alert.spec.js --project chromium`
- Các TC được automat: TC-01, TC-02, TC-03, TC-04, TC-05, TC-06, TC-07, TC-08, TC-09, TC-10, TC-11 (qua API)
- TC-12 là case checklist/privacy, không phải test Playwright riêng

## 2. API test (manual, Postman/curl)

Base URL: `http://localhost:8080`
Auth: Bearer token từ `C:\Users\pipe\AppData\Local\Temp\kilo\api_token.txt`

| TC | Method | Endpoint | Body | Expected |
|:---|:---|:---|:---|:---|
| TC-01 | GET | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings` | — | 200 |
| TC-01 | GET | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts?openOnly=false&days=7` | — | 200, mảng |
| TC-02 | PUT | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings` | 8 field | 200, readback đúng |
| TC-03 | PUT | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings` | 6 field (không smsConfigured/voiceConfigured) | 200 |
| TC-04 | POST | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings/test` | — | 200 |
| TC-05 | PUT | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings` | `phones:["abc"]` | 400 URGENT_PHONE_INVALID |
| TC-06 | PUT | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings` | `enabled:true, phones:[]` | 400 URGENT_PHONE_REQUIRED |
| TC-07 | PUT | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings` | `smsFlash:false, voiceCall:false` | 400 URGENT_CHANNEL_REQUIRED |
| TC-08 | PUT | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings` | 6 SĐT / 5 SĐT | 400 / 200 |
| TC-09 | GET/PUT | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings` | — (CS_STAFF token) | 403 |
| TC-10 | POST | `/api/v1/feedbacks` | `urgentCallback:true` | 201, alert tạo được |
| TC-11 | POST | `/api/v1/businesses/{b}/branches/{br}/urgent-alerts/{feedbackId}/acknowledge` | `{"note":"..."}` | 204 |

## 3. Bằng chứng màn hình (Flutter Web)

- `TC-01.png`: Màn `/alerts/urgent` render được, hiển thị danh sách cảnh báo khẩn
- `TC-09.png`: Danh sách cảnh báo hiển thị SĐT thật để bấm "Gọi khách"

## 4. Evidence artifacts

- `testing/SCRUM-399/evidence/final_run.log` — log chạy Playwright spec
- `testing/SCRUM-399/evidence/TC-00_RUN.txt` — tóm tắt kết quả chạy
- `testing/SCRUM-399/evidence/TC-01.png` — màn hình TC-01
- `testing/SCRUM-399/evidence/TC-09.png` — màn hình TC-09/TC-12
- `testing/SCRUM-399/evidence/BUG-399-01-ACK-502.txt` — evidence trước fix (lưu trữ)
- `testing/SCRUM-399/evidence/BUG-399-02-6FIELD-400.txt` — evidence trước fix (lưu trữ)
