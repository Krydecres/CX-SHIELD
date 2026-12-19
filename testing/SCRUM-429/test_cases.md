# Test Cases — SCRUM-429: [E22.1] Kiểm thử chức năng ví voucher & lịch sử khảo sát (M2-05)

- **Jira Ticket:** `SCRUM-429` (Nhãn: `qa-bb`, `Sau-MVP`)
- **Story cha:** `SCRUM-174` (`[E22.1] Ví Voucher & Lịch Sử Khảo Sát`)
- **Task code đối ứng:** `SCRUM-298` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Công cụ:** Playwright + Chrome (CDP tab đã đăng nhập), Backend 8080, Flutter Web 3000, Supabase thật
- **Thư mục bằng chứng:** `testing/SCRUM-429/evidence/`

---

## 0. Đường dẫn và data thật

- Route voucher: `/voucher` (`router.dart:227-247`), không phải `/voucher?qr=...`.
- Màn voucher đọc query: `voucherCode, name, type, value, rewardId, expiresAt, conditions` hoặc restore từ storage. `qr` là param của màn khảo sát (`/survey`, `/s/:code`), không dùng cho voucher.
- Màn render là **M2-02: Voucher của bạn** (`m2_02_voucher_screen.dart:174`); không có UI lịch sử khảo sát.
- Endpoint `/api/v1/customers/voucher/{code}` và `/api/v1/customers/survey-history` **không tồn tại** → 404 (kiểm tra với token thật).

---

## 1. Bảng Test Cases chi tiết

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
|:---|:---|:---|:---|:---|:---|:---|:---:|:---|:---|
| **TC-01** | Chức năng | Mở trang voucher qua link | Link hợp lệ `?voucherCode=...&expiresAt=future` | 1. Mở `/voucher?<params>`<br>2. Kiểm tra QR/code/điều kiện | Màn voucher hiển thị thông tin | Màn voucher render (QR, mã, hạn dùng, điều kiện) | **PASS** | `evidence/TC-01-valid.png` | — |
| **TC-02** | Chức năng | Xem voucher còn hạn | Voucher còn hạn | 1. Mở link voucher hợp lệ<br>2. Kiểm tra trạng thái còn hạn | Hiển thị "Thời gian còn lại" và mã | Màn voucher hợp lệ render, khác với màn không offer | **PASS** | `evidence/TC-01-valid.png` | — |
| **TC-03** | Chức năng | Xem lịch sử khảo sát | Có lịch sử khảo sát | 1. Mở M2-05<br>2. Xem lịch sử | Có danh sách lịch sử khảo sát | Màn M2-02 không có UI lịch sử; API `/survey-history` 404 | **BLOCKED** | — | — |
| **TC-04** | Chức năng | Sao chép mã voucher | Voucher hợp lệ | 1. Bấm "Sao chép mã voucher"<br>2. Kiểm tra clipboard | SnackBar "Đã sao chép mã voucher" | Chưa click (không có selector Flutter ổn định); nút tồn tại tại `m2_02_voucher_screen.dart:317-321` | **BLOCKED** | — | — |
| **TC-05** | Chức năng | Lưu ảnh voucher | Voucher hợp lệ | 1. Bấm "Lưu ảnh voucher"<br>2. Kiểm tra file/SnackBar | Tải PNG hoặc SnackBar lỗi rõ ràng | Chưa click; nút tồn tại tại `:323-331` | **BLOCKED** | — | — |
| **TC-06** | Chức năng | Voucher không tìm thấy | Link không có voucher | 1. Mở `/voucher` không params<br>2. Kiểm tra thông báo | "Không tìm thấy thông tin voucher..." | Màn hiển thị thông báo không tìm thấy | **PASS** | `evidence/TC-06-not-found.png` | — |
| **TC-07** | Chức năng | Voucher đã hết hạn | `expiresAt` trong quá khứ | 1. Mở link voucher hết hạn<br>2. Kiểm tra thông báo | "Voucher đã hết hạn." / trạng thái hết hạn | Màn expired render | **PASS** | `evidence/TC-07-expired.png` | — |
| **TC-08** | Chức năng | F5 reload khôi phục voucher | Đã mở voucher hợp lệ | 1. Mở voucher<br>2. F5/reload<br>3. Kiểm tra voucher vẫn còn | Mở lại đúng voucher | URL giữ nguyên query voucher; màn re-render (ảnh khác do đồng hồ đếm) | **PASS** | `evidence/TC-08-reload.png` | — |
| **TC-09** | Chức năng | Test thật bằng tay | App chạy | 1. Test tay trên app | Kết quả đúng như spec | Chưa thực hiện tay | **BLOCKED** | — | — |
| **TC-10** | Chức năng | Gặp lỗi thật → tạo Bug | — | 1. Quan sát lỗi app | Có Bug nếu lỗi app | Không tái phát lỗi app; không tạo Bug | **PASS** | — | — |

---

## 2. Bảng tổng hợp kết quả

- **Tổng số Test Case:** `10`
- **PASS:** `6` (`60%`)
- **BLOCKED:** `4` (`40%`)
- **FAIL:** `0` (`0%`)
- **Bug app thật:** `0`

---

## 3. Danh sách Bug phát hiện

**Không có bug app thật.** Lỗi script:

| Lỗi script | Chi tiết |
|:---|:---|
| Sai query param | `?qr=` thay vì `voucherCode/...` |
| Endpoint API giả định | `/customers/voucher/{code}`, `/survey-history` → 404 |
| Timeout 30s | `page.goto` mặc định khi JIT còn nạp |
| Tài khoản test không tồn tại | 401 nếu dùng `test@example.com` |

Không tạo Jira bug theo yêu cầu.

---

## 4. Comment mẫu dán lên Jira (SCRUM-429)

```
Kiểm thử SCRUM-429 (qa-bb, E22.1 M2-05) cập nhật 18/12/2026.

Tổng: 10 TC — PASS 6 | BLOCKED 4 | FAIL 0 | Bug app thật: 0

- TC-01/02: voucher hợp lệ render (ảnh TC-01-valid.png)
- TC-06: /voucher không offer → thông báo không tìm thấy (TC-06-not-found.png)
- TC-07: voucher hết hạn render (TC-07-expired.png)
- TC-08: F5 giữ query/URL, màn re-render (TC-08-reload.png)
- TC-10: không tái phát lỗi app

Lỗi ban đầu là script: ?qr= không được màn voucher đọc; /customers/voucher/* và /survey-history không tồn tại (404); timeout 30s do JIT.
BLOCKED: TC-03 (không có UI lịch sử khảo sát trên M2-02), TC-04/05 (chưa click copy/lưu ảnh), TC-09 (chưa test tay).

Không tạo bug vì không tái phát lỗi app. Link artifacts: testing/SCRUM-429/
```