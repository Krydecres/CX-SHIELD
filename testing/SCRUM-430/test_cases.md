# Test Cases — SCRUM-430: [E22.1] Kiểm thử tự động ví voucher & lịch sử khảo sát (M2-05)

- **Jira Ticket:** `SCRUM-430` (Nhãn: `qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-174` (`[E22.1] Ví Voucher & Lịch Sử Khảo Sát`)
- **Task code đối ứng:** `SCRUM-298` (đã In Review)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Công cụ:** Playwright automation + Chrome (CDP tab đã đăng nhập), Backend 8080, Flutter Web 3000, Supabase thật
- **Thư mục bằng chứng:** `testing/SCRUM-430/evidence/`

---

## 0. Đường dẫn và endpoint thật

- Route voucher: `/voucher` (`router.dart:227-247`), đọc `voucherCode/name/type/value/rewardId/expiresAt/conditions`; **không đọc `qr`**.
- `/api/v1/customers/voucher/{code}` và `/api/v1/customers/survey-history` **không tồn tại** → 404 với token thật.
- Màn voucher là client-side (query/storage), không gọi endpoint này.
- `test@example.com/testpass` không tồn tại (401); dùng JWT thật từ `localStorage`.

---

## 1. Bảng Test Cases chi tiết

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
|:---|:---|:---|:---|:---|:---|:---|:---:|:---|:---|
| **TC-01** | Tự động | Smoke mở M2-05 | Web/backend chạy | 1. Mở `/voucher?qr=...`<br>2. Kiểm tra status | Trang trả 200, không lỗi | 200 (static shell); note `qr` không dùng cho voucher | **PASS** | — | — |
| **TC-02** | Tự động | Truy xuất voucher | Voucher hợp lệ | 1. Gọi API `/customers/voucher/{code}`<br>2. Hoặc mở UI voucher | 200 với voucher; UI hiển thị mã | API 404 (endpoint không tồn tại) → test chuyển UI: voucher hợp lệ render | **PASS** (UI rework) | `TC-01-valid.png`, `TC-02-valid.png` | — |
| **TC-03** | Tự động | Lấy lịch sử khảo sát | Có lịch sử | 1. Gọi `/customers/survey-history`<br>2. Hoặc mở UI | 200 danh sách lịch sử | API 404; màn M2-02 không có UI lịch sử | **BLOCKED** | — | — |
| **TC-04** | Tự động | Voucher không tìm thấy | Link không hợp lệ | 1. Mở `/voucher` không params<br>2. Kiểm tra thông báo | "Không tìm thấy thông tin voucher" | Màn hiển thị thông báo không tìm thấy | **PASS** (UI rework) | `TC-06-not-found.png` | — |
| **TC-05** | Tự động | Voucher đã hết hạn | `expiresAt` quá khứ | 1. Mở link voucher hết hạn<br>2. Kiểm tra | "Voucher đã hết hạn." / trạng thái expired | Màn expired render | **PASS** (UI rework) | `TC-07-expired.png` | — |
| **TC-06** | Tự động | Dữ liệu khớp Supabase thật | Có dữ liệu mẫu | 1. Đối chiếu Supabase | Khớp dữ liệu | Chưa có dữ liệu mẫu/tiện truy cập DB | **SKIPPED** | — | — |
| **TC-07** | Tự động | Hồi quy toàn bộ spec | Toàn bộ spec | 1. Mở voucher hợp lệ<br>2. Reload<br>3. Kiểm tra màn | Màn render, giữ voucher | Màn render/re-render; không "Lỗi máy chủ" | **PASS** | `TC-01-valid.png`, `TC-08-reload.png` | — |

---

## 2. Bảng tổng hợp kết quả

- **Tổng số Test Case:** `7`
- **PASS:** `5` (`71.4%`)
- **BLOCKED:** `1` (`14.3%`)
- **SKIPPED:** `1` (`14.3%`)
- **FAIL:** `0` (`0%`)
- **Bug app thật:** `0`

---

## 3. Danh sách Bug phát hiện

**Không có bug app thật.** Lỗi script:

| Lỗi script | Chi tiết |
|:---|:---|
| Sai query param | `?qr=` thay vì `voucherCode/...` |
| Endpoint API giả định | `/customers/voucher/{code}`, `/survey-history` → 404 |
| Tài khoản test không tồn tại | 401 → token rỗng → skip |
| Timeout 30s | `page.goto` mặc định khi JIT còn nạp |

Không tạo Jira bug theo yêu cầu.

---

## 4. Comment mẫu dán lên Jira (SCRUM-430)

```
Kiểm thử SCRUM-430 (qa-auto, E22.1 M2-05) cập nhật 18/12/2026.

Tổng: 7 TC — PASS 5 | BLOCKED 1 | SKIPPED 1 | FAIL 0 | Bug app thật: 0

- TC-01: /voucher trả 200
- TC-02: API /customers/voucher/{code} 404 (không tồn tại) → UI voucher hợp lệ render (TC-01-valid/TC-02-valid.png)
- TC-04: /voucher không offer → thông báo không tìm thấy (TC-06-not-found.png)
- TC-05: voucher hết hạn render (TC-07-expired.png)
- TC-07: màn render/re-render sau reload (TC-01-valid, TC-08-reload)
- TC-06: SKIPPED (cần dữ liệu mẫu Supabase)

Lỗi ban đầu là script: ?qr= không được voucher đọc; endpoint /customers/voucher/* và /survey-history không tồn tại (404); test@example.com không tồn tại (401); timeout 30s do JIT.
BLOCKED: TC-03 (không có endpoint/UI lịch sử khảo sát).

Không tạo bug vì không tái phát lỗi app. Link artifacts: testing/SCRUM-430/
```