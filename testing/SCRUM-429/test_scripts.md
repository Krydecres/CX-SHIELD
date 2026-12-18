# Test Scripts — SCRUM-429: Kiểm thử chức năng ví voucher (qa-bb)

## 1. Playwright spec (đã cập nhật)

File: `e2e/scrum_429_e22_1_voucher_history.spec.js`

Các sửa so với bản cũ:
- URL voucher: `?qr=...` → `?voucherCode=...&name=...&type=...&value=...&rewardId=...&expiresAt=...&conditions=...` (màn voucher không đọc `qr`; `qr` là param của `/survey`).
- Bỏ các giả định API `/api/v1/customers/voucher/{code}` và `/survey-history` (không tồn tại → 404); màn voucher là client-side.
- TC-03/TC-04/TC-05: `test.skip` với lý do rõ (không có UI lịch sử; chưa click copy/lưu ảnh do không có selector Flutter).
- TC-06: `/voucher` không params → trạng thái không tìm thấy.
- TC-07: voucher `expiresAt` trong quá khứ.
- TC-08: reload và kiểm tra URL vẫn giữ `voucherCode`.

## 2. Lệnh chạy

```powershell
cd E:\java\new2\CX-SHIELD
npx playwright test e2e/scrum_429_e22_1_voucher_history.spec.js
```

## 3. Kết quả kiểm thử (18/12/2026, trên Chrome đã đăng nhập)

| Test Case | Trạng thái | Kết quả thực tế |
|:---|:---:|:---|
| TC-01 | PASS | Voucher hợp lệ render; ảnh `TC-01-valid.png` |
| TC-02 | PASS | Voucher còn hạn render; ảnh `TC-02-valid.png` |
| TC-03 | BLOCKED | Không có UI/API lịch sử khảo sát |
| TC-04 | BLOCKED | Chưa click copy (không có selector Flutter) |
| TC-05 | BLOCKED | Chưa click lưu ảnh |
| TC-06 | PASS | `/voucher` không offer → "Không tìm thấy..." (ảnh `TC-06-not-found.png`) |
| TC-07 | PASS | Voucher hết hạn render (ảnh `TC-07-expired.png`) |
| TC-08 | PASS | Reload giữ query voucher; URL chứa `voucherCode`; ảnh `TC-08-reload.png` |

Bug app thật: 0. Lỗi ban đầu là script (sai query param, endpoint 404, timeout 30s do JIT).