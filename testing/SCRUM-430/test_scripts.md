# Test Scripts — SCRUM-430: Kiểm thử tự động ví voucher & lịch sử khảo sát (qa-auto)

## 1. Playwright automation spec (đã chạy thực tế)

File: `e2e/scrum_430_e22_1_voucher_history_auto.spec.js`

**Kết quả chạy (2026-12-18 02:xx):**
```
Running 7 tests using 1 worker

  ok 1 TC-01: Smoke test mở M2-05 (1.6s)
  -  2 TC-02: Truy xuất voucher qua API (skipped)
  -  3 TC-03: Lấy lịch sử khảo sát của khách (skipped)
  -  4 TC-04: Voucher không tìm thấy (skipped)
  -  5 TC-05: Voucher đã hết hạn (skipped)
  -  6 TC-06: Dữ liệu khớp Supabase thật (skipped)
  x  7 TC-07: Hồi quy toàn bộ spec

  1 failed: TC-07 - Test timeout of 30000ms exceeded on page.goto

  1 passed, 1 failed, 5 skipped (36.6s)
```

## 2. Lệnh chạy automation

```powershell
# Tại thư mục CX-SHIELD
cd E:\java\new2\CX-SHIELD
npx playwright test e2e/scrum_430_e22_1_voucher_history_auto.spec.js
npx playwright show-report
```

## 3. Kết quả chạy (đã thực thi)

| Test Case | Trạng thái | Thời gian | Bằng chứng | Ghi chú |
|:---|:---:|:---:|:---|:---|
| TC-01 | PASS | 1.6s | — | Smoke test mở M2-05 thành công |
| TC-02 | SKIPPED | — | — | authToken rỗng (login 401) |
| TC-03 | SKIPPED | — | — | authToken rỗng (login 401) |
| TC-04 | SKIPPED | — | — | authToken rỗng (login 401) |
| TC-05 | SKIPPED | — | — | authToken rỗng (login 401) |
| TC-06 | SKIPPED | — | — | Cần dữ liệu mẫu Supabase |
| TC-07 | FAIL | timeout 30s | — | Flutter Web không render route /#/voucher |

## 4. Lỗi cần khắc phục

1. **authToken rỗng (401):** Tài khoản `test@example.com`/`testpass` không tồn tại. Cần tạo tài khoản test hoặc thay đổi credentials trong spec.
2. **Flutter Web không render route:** TC-07 timeout do Flutter Web không render route `/#/voucher`. Cần kiểm tra `lib/app/router.dart` và `lib/main.dart`.

## 5. Cập nhật 18/12/2026 — script sửa và kết quả thực tế

- URL voucher: `?qr=` → `?voucherCode=...&expiresAt=...` (màn voucher không đọc `qr`; `qr` là param của `/survey`).
- Bỏ giả định API `/api/v1/customers/voucher/{code}` và `/survey-history` (không tồn tại → 404); màn voucher client-side.
- Spec mới: TC-02/04/05/07 kiểm tra UI render + chụp ảnh; TC-03/06 skip có lý do; TC-07 reload kiểm tra URL giữ `voucherCode`.
- Kết quả thực tế: TC-01/02/04/05/07 PASS (render, ảnh trong evidence), TC-03 BLOCKED (không có UI/API lịch sử), TC-06 SKIPPED (cần dữ liệu Supabase). Bug app thật: 0.
