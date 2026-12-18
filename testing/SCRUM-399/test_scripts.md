# Test Scripts — SCRUM-399: Kiểm thử chức năng cảnh báo khẩn (qa-bb)

## 1. Playwright spec (đã chạy thực tế)

File: `e2e/scrum_399_e26_2_urgent_alert.spec.js`

- 11 test API black box, **0 `test.skip`**, **0 BLOCKED**.
- Dùng IDs thật: business `fc271221-b125-4ee0-9931-4b77369ced94`, branch `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`.
- Tài khoản quản lý qua `TEST_EMAIL`/`TEST_PASS`; CS_STAFF tự register/add trong spec; `RESPONSE_ID` cho TC-10/TC-11.

## 2. Lệnh chạy Playwright

```powershell
cd E:\java\new2\CX-SHIELD
$env:TEST_EMAIL="longcuongctb@gmail.com"
$env:TEST_PASS="<mat-khau-test-khong-commit>"   # đặt tại máy, không commit
$env:RESPONSE_ID="18f7ef9a-22e7-4bf0-9ee7-b878e5ee6625"
npx playwright test e2e/scrum_399_e26_2_urgent_alert.spec.js --reporter=line
```

Lưu ý: `playwright.config.js` không khai báo `projects`; không dùng `--project=chromium`.
Có thể thêm `--reporter=html` để có HTML report (không bắt buộc).

## 3. Kết quả chạy cuối (2026-12-18)

```
Running 11 tests using 1 worker
  ...
  2 failed
  9 passed (1.3m)
```

| Test | Trạng thái | Ghi chú |
|:---|:---:|:---|
| TC-01 GET settings/list 200 | PASS | — |
| TC-02 PUT 8 field/readback/khôi phục | PASS | settings về `enabled:false, phones:[]` |
| TC-03 PUT 6 field editable -> 200 | **FAIL** | hiện 400 `BAD_REQUEST` (BUG-399-02) |
| TC-04 test send -> 200 | PASS | `sent:false` do chưa cấu hình SMS provider (môi trường) |
| TC-05 SĐT sai định dạng -> 400 | PASS | `URGENT_PHONE_INVALID` |
| TC-06 Bỏ trống SĐT -> 400 | PASS | `URGENT_PHONE_REQUIRED` |
| TC-07 Không kênh -> 400 | PASS | `URGENT_CHANNEL_REQUIRED` |
| TC-08 6 số -> 400 / 5 số -> 200 | PASS | `URGENT_PHONE_LIMIT` / biên |
| TC-09 CS_STAFF -> 403 | PASS | message DENIED |
| TC-10 Tạo góp ý urgent -> alert | PASS | `failedCount:1`, `errors` SMS chưa cấu hình |
| TC-11 ACK -> 204 | **FAIL** | hiện 502 `UPSTREAM_ERROR` (BUG-399-01) |

Bằng chứng: `evidence/final_run.log`, `evidence/TC-00_RUN.txt`, `evidence/TC-00_RUN.zip`,
`evidence/TC-03_FAIL.txt`, `evidence/TC-11_FAIL.txt`, `evidence/BUG-399-01-ACK-502.txt`,
`evidence/BUG-399-02-6FIELD-400.txt`, `evidence/run-artifacts/`.

## 4. Lưu ý kỹ thuật

- Flutter UI canvas nằm trong shadow root `FLT-GLASS-PANE`; Playwright không click được dialog bằng selector ổn định. Các case TC-03..TC-09 được kiểm thử qua API tương đương hành vi dialog; TC-01/TC-12 có ảnh màn hình/verifikasi API.
- Spec tạo góp ý urgent QA trên `RESPONSE_ID` test; không xóa được bằng API hiện có, nên dữ liệu QA còn lại. Cấu hình settings được khôi phục trong `afterAll`.
- ACK hiện 502 do `UrgentAlertService.java:297` insert `status="DELIVERED"` (cần kiểm tra enum `delivery_status`); đây là BUG-399-01, chưa sửa code vì ngoài phạm vi QA/đã có yêu cầu không tạo Bug Jira.