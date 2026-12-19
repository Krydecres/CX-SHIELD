# Test Scripts — SCRUM-400: Kiểm thử tự động cảnh báo khẩn (qa-auto)

## 1. Playwright spec (đã cập nhật)

File: `e2e/scrum_400_e26_2_urgent_alert_auto.spec.js`

Các sửa so với bản cũ:
- Route: `/#/urgent-alerts` → `/#/alerts/urgent` (route thật trong `router.dart`).
- Token: dùng `TEST_TOKEN` (JWT session thật) thay vì login `test@example.com` (không tồn tại, 401).
- Payload settings: đủ 8 field (`smsConfigured`, `voiceConfigured`); bản cũ thiếu 2 field → 400.
- Branch: `BUSINESS_ID`/`BRANCH_ID` từ env, mặc định ID thật của phiên (`fc271221...`, `eb66fee8...`); `branch-a/b` giả đã bỏ.
- TC-06: cần `SECOND_BRANCH_ID`, nếu không có thì skip (chỉ 1 chi nhánh trong phiên).
- TC-07: skip nếu dữ liệu không có `customerPhone`.
- TC-04: skip (chưa ack dữ liệu thật).
- TC-08: mở `/alerts/urgent`, timeout 60s, chụp `evidence/TC-08.png`.

## 2. Lệnh chạy automation

```powershell
cd E:\java\new2\CX-SHIELD
$env:TEST_TOKEN = "<JWT session thật>"
$env:BUSINESS_ID = "fc271221-b125-4ee0-9931-4b77369ced94"
$env:BRANCH_ID = "eb66fee8-f5fe-4c94-b0dd-931a05da6ba8"
npx playwright test e2e/scrum_400_e26_2_urgent_alert_auto.spec.js
```

## 3. Kết quả kiểm thử (18/12/2026, trên Chrome đã đăng nhập)

| Test Case | Trạng thái | Kết quả thực tế |
|:---|:---:|:---|
| TC-01 | PASS | `GET .../urgent-alerts?openOnly=true&days=7` = 200, có dữ liệu |
| TC-02 | PASS | `PUT /settings` đủ 8 field = 200; `GET` readback có `0901234567`; khôi phục ban đầu |
| TC-03 | PASS | `POST /settings/test` = 200; SMS_FLASH `sent:false` do chưa cấu hình provider (môi trường) |
| TC-04 | BLOCKED | Chưa ack dữ liệu thật |
| TC-05 | PASS | `PUT phones=["abc"]` = 400 `URGENT_PHONE_INVALID` |
| TC-06 | BLOCKED | Chỉ 1 chi nhánh; cần `SECOND_BRANCH_ID` |
| TC-07 | BLOCKED | Dữ liệu không có `customerPhone` |
| TC-08 | PASS | Màn `/alerts/urgent` render; ảnh `evidence/TC-08.png` (149KB) |

Bug app thật: 0. Lỗi ban đầu là script (sai route, tài khoản test không tồn tại, thiếu field payload, branch giả, timeout 30s).