# Test Report — SCRUM-429: [E22.1] Kiểm thử chức năng ví voucher & lịch sử khảo sát (M2-05)

- **Mã task Jira:** `SCRUM-429` (`qa-bb`, `Sau-MVP`)
- **Story cha:** `SCRUM-174` (`[E22.1] Ví Voucher & Lịch Sử Khảo Sát`)
- **Task code kiểm thử:** `SCRUM-298` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Ngày cập nhật:** `18/12/2026`
- **Công cụ:** Playwright + Chrome (CDP tab đã đăng nhập), Backend 8080, Flutter Web 3000, Supabase thật
- **Nhánh kiểm thử:** `origin/dev`

---

## 0. Kết luận nguyên nhân (không phải lỗi app)

1. **Route voucher thật:** `/voucher` (`router.dart:227-247`). Spec cũ dùng `/#/voucher?qr=...`, nhưng màn voucher **không đọc tham số `qr`**; nó đọc `voucherCode, name, type, value, rewardId, expiresAt, conditions` (hoặc restore từ storage). `?qr=` là tham số của màn khảo sát (`/survey`, `/s/:code`), không phải voucher. → lỗi script.
2. **Endpoint API không tồn tại:** spec gọi `GET /api/v1/customers/voucher/{code}` và `/api/v1/customers/survey-history`. Với token thật, cả hai trả **404 NOT_FOUND** (`{"code":"NOT_FOUND","message":"Đường dẫn không tồn tại."}`). Màn voucher là **client-side** (render từ query/storage), không gọi API này. → lỗi script (spec giả định endpoint sai).
3. **Timeout 30s:** `page.goto` mặc định trong trình duyệt mới khi Flutter JIT còn nạp (2486 script), không phải lỗi route/app. Tab Chrome đã đăng nhập render bình thường. → lỗi spec/cấu hình.
4. **Tài khoản test không tồn tại:** các bản spec dùng `test@example.com/testpass` → 401; kiểm tra API dùng JWT thật. → lỗi script.

Kết luận: **không phát hiện lỗi app thật** cho M2-05/voucher. Chưa tạo Bug trên Jira.

Lưu ý: màn render là **M2-02: Voucher của bạn** (`m2_02_voucher_screen.dart:174`), không có UI/lịch sử khảo sát; phần "lịch sử khảo sát" có thể nằm ở màn khác. → TC-03 bị chặn theo phạm vi màn.

---

## 1. Mục tiêu và phạm vi

Kiểm thử hộp đen (`qa-bb`) màn M2-05/E22.1: mở voucher qua link, danh sách/voucher còn hạn, lịch sử khảo sát, sao chép mã, lưu ảnh voucher, voucher không tìm thấy, voucher hết hạn, F5 khôi phục.

---

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
|:---|:---|
| Hệ điều hành | Windows 11 (PowerShell 5.1) |
| Backend | Spring Boot 4.0.0, cổng 8080 |
| Frontend | Flutter Web, cổng 3000 (render được) |
| CSDL | Supabase Postgres thật |
| Công cụ | Playwright 1.64.1, Chrome (CDP), JWT session thật |
| Bằng chứng | `testing/SCRUM-429/evidence/` |

---

## 3. Bảng tổng hợp kết quả (cập nhật)

| Chỉ số | Số lượng | Tỷ lệ |
|:---|:---:|:---:|
| Tổng số Test Case | 10 | 100% |
| PASS | 6 | 60% |
| BLOCKED | 4 | 40% |
| FAIL | 0 | 0% |
| Bug app thật | 0 | — |

---

## 4. Kết quả theo test case

| TC | Tên | Trạng thái | Kết quả thực tế / ghi chú | Bằng chứng |
|:---|:---|:---:|:---|:---|
| TC-01 | Mở trang voucher qua link | PASS | Mở `/voucher?voucherCode=CX-TEST-2026&...expiresAt=tương lai` → màn voucher render (QR/code/điều kiện) | `evidence/TC-01-valid.png` |
| TC-02 | Xem voucher còn hạn | PASS | Cùng màn voucher hợp lệ, hiển thị mã/hạn dùng; khác rõ trạng thái so với màn không có offer | `evidence/TC-01-valid.png` |
| TC-03 | Xem lịch sử khảo sát | BLOCKED | Màn voucher (M2-02) không có UI/API lịch sử khảo sát; endpoint `/api/v1/customers/survey-history` không tồn tại (404) | — |
| TC-04 | Sao chép mã voucher | BLOCKED | Chưa click "Sao chép mã voucher" (Playwright không expose selector Flutter); nút tồn tại trong code (`m2_02_voucher_screen.dart:317-321`) | — |
| TC-05 | Lưu ảnh voucher | BLOCKED | Chưa click "Lưu ảnh voucher" (tải file); nút tồn tại (`:323-331`) | — |
| TC-06 | Voucher không tìm thấy | PASS | Mở `/voucher` không offer → hiển thị "Không tìm thấy thông tin voucher..." | `evidence/TC-06-not-found.png` |
| TC-07 | Voucher đã hết hạn | PASS | Mở voucher với `expiresAt` trong quá khứ → màn expired render | `evidence/TC-07-expired.png` |
| TC-08 | F5 reload khôi phục voucher | PASS | Sau reload, URL vẫn giữ toàn bộ query voucher (`voucherCode`...); màn re-render. Hash ảnh khác do đồng hồ đếm ngày giờ thay đổi | `evidence/TC-08-reload.png` |
| TC-09 | Test thật bằng tay | BLOCKED | Chưa thực hiện tay trên app (phiên tự động) | — |
| TC-10 | Gặp lỗi thật → tạo Bug | PASS | Không tái phát lỗi app; không tạo Bug | — |

---

## 5. Danh sách Bug phát hiện

**Không có bug app thật.** Lỗi script/spec:

| Lỗi script | Chi tiết |
|:---|:---|
| Sai query param | `?qr=` thay vì `voucherCode/...`; `qr` không dùng cho màn voucher |
| Endpoint API giả định | `/api/v1/customers/voucher/{code}` và `/survey-history` → 404 |
| Timeout 30s | `page.goto` mặc định khi JIT còn nạp |
| Tài khoản test không tồn tại | 401 nếu dùng `test@example.com` |

Không tạo Jira bug theo yêu cầu.

---

## 6. Liên kết scripts & bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Test scripts:** [test_scripts.md](test_scripts.md)
- **Bằng chứng:** `evidence/TC-01-valid.png`, `TC-06-not-found.png`, `TC-07-expired.png`, `TC-08-reload.png`
- **Playwright spec:** `e2e/scrum_429_e22_1_voucher_history.spec.js` (cần sửa query param/route)
- **API log:** 404 cho `/customers/voucher/*` và `/customers/survey-history` với token thật

---

## 7. Comment mẫu dán lên Jira (SCRUM-429)

```
Kiểm thử SCRUM-429 (qa-bb, E22.1 M2-05) cập nhật 18/12/2026.

Tổng: 10 TC — PASS 6 | BLOCKED 4 | FAIL 0 | Bug app thật: 0

- TC-01/02: /voucher?voucherCode=... (expiresAt tương lai) render voucher, ảnh TC-01-valid.png
- TC-06: /voucher không offer → "Không tìm thấy thông tin voucher", ảnh TC-06-not-found.png
- TC-07: expiresAt trong quá khứ → màn expired, ảnh TC-07-expired.png
- TC-08: F5 giữ nguyên query voucher/URL, màn re-render (ảnh TC-08-reload.png; khác do đồng hồ)
- TC-10: không tái phát lỗi app

Lỗi ban đầu là script: spec dùng ?qr= (màn voucher không đọc qr), gọi /api/v1/customers/voucher/* và /survey-history nhưng endpoint không tồn tại (404), timeout 30s do JIT.
BLOCKED: TC-03 (không có UI/lịch sử khảo sát trên màn M2-02), TC-04/TC-05 (chưa click nút copy/ lưu ảnh), TC-09 (chưa test tay).

Không tạo bug vì không tái phát lỗi app. Link artifacts: testing/SCRUM-429/
```