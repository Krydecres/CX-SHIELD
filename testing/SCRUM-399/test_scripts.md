# Test Scripts — SCRUM-399: Kiểm thử chức năng cảnh báo khẩn (qa-bb)

## 1. Playwright spec (đã chạy thực tế)

File: `e2e/scrum_399_e26_2_urgent_alert.spec.js`

**Kết quả chạy (2026-12-18 02:xx):**
```
Running 10 tests using 1 worker
10 failed - tất cả do page.goto timeout 30s trên Flutter Web cổng 3000
```

## 2. Lệnh chạy Playwright

```powershell
# Tại thư mục CX-SHIELD
cd E:\java\new2\CX-SHIELD
npx playwright test e2e/scrum_399_e26_2_urgent_alert.spec.js
```

## 3. Kết quả chạy (đã thực thi)

| Test Case | Trạng thái | Thời gian | Bằng chứng | Ghi chú |
|:---|:---:|:---:|:---|:---|
| TC-01 | FAIL | timeout 30s | — | Flutter Web không phản hồi |
| TC-02 | FAIL | timeout 30s | — | Flutter Web không phản hồi |
| TC-03 | FAIL | timeout 30s | — | Flutter Web không phản hồi |
| TC-04 | FAIL | timeout 30s | — | Flutter Web không phản hồi |
| TC-05 | FAIL | timeout 30s | — | Flutter Web không phản hồi |
| TC-06 | FAIL | timeout 30s | — | Flutter Web không phản hồi |
| TC-07 | FAIL | timeout 30s | — | Flutter Web không phản hồi |
| TC-08 | FAIL | timeout 30s | — | Flutter Web không phản hồi |
| TC-09 | FAIL | timeout 30s | — | Flutter Web không phản hồi |
| TC-10 | FAIL | timeout 30s | — | Flutter Web không phản hồi |

## 4. Lỗi cần khắc phục

Flutter Web tại `http://localhost:3000` đang listen nhưng không render trang khi Playwright điều hướng đến route `/#/urgent-alerts`. Cần kiểm tra `lib/app/router.dart` và `lib/main.dart` để đảm bảo goRouter xử lý đúng route `#/urgent-alerts`.

## 5. Cập nhật 18/12/2026 — script sửa và kết quả thực tế

- Route thật: `/alerts/urgent` (không phải `/urgent-alerts`); settings là **dialog** trên màn này, không có `/settings` con.
- Tài khoản `test@example.com/testpass` không tồn tại (401). Spec mới dùng `TEST_TOKEN` (JWT session thật) và branch/business ID thật.
- Payload settings phải đủ 8 field (`smsConfigured`, `voiceConfigured`); bản cũ thiếu 2 field → 400.
- Spec đã viết lại theo API + smoke màn hình; TC-02/TC-05 skip (không sửa dữ liệu thật / cần token non-manager), TC-09 skip khi dữ liệu không có SĐT.

Kết quả thực tế: TC-01 PASS (list 200), TC-03 PASS (PUT/GET 200, readback có SĐT), TC-04 PASS (test 200), TC-06/07/08 PASS (400 đúng mã), TC-10 PASS (delivery FAILED), TC-02/TC-05/TC-09 BLOCKED. Cấu hình được khôi phục ban đầu. Bug app thật: 0.
