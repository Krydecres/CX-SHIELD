# Test Cases — SCRUM-400: [E26.2] Kiểm thử tự động cảnh báo khẩn gọi lại / SMS Flash (X4-03)

- **Jira Ticket:** `SCRUM-400` (Nhãn: `qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code đối ứng:** `SCRUM-288` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Công cụ:** Playwright automation + Chrome (CDP tab đã đăng nhập), Backend 8080, Flutter Web 3000, Supabase thật
- **Thư mục bằng chứng:** `testing/SCRUM-400/evidence/`

---

## 0. Đường dẫn, tài khoản và payload thật

- Route X4-03: `/alerts/urgent` (`router.dart:81,365`), không phải `/urgent-alerts`.
- `test@example.com/testpass` **không tồn tại** (login 401); dùng JWT thật từ `localStorage['flutter.cxshield.backend_auth']`.
- Settings cần đủ 8 field (`enabled, phones, smsFlash, voiceCall, onUrgentCallback, onCrisis, smsConfigured, voiceConfigured`); thiếu 2 field cuối → 400.
- Branch/business thật: `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8` / `fc271221-b125-4ee0-9931-4b77369ced94`.

---

## 1. Bảng Test Cases chi tiết

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
|:---|:---|:---|:---|:---|:---|:---|:---:|:---|:---|
| **TC-01** | Tự động | Smoke: mở X4-03, danh sách không lỗi | Web/backend chạy, token session thật | 1. Mở `/alerts/urgent`<br>2. Gọi `GET .../urgent-alerts`<br>3. Kiểm tra status | Trang tải, API 200, dữ liệu chi nhánh | Màn render; `GET .../urgent-alerts?openOnly=true&days=7` = 200, có 1 alert | **PASS** | Network log / màn hình | — |
| **TC-02** | Tự động | Lưu và đọc lại settings | Quản lý, token thật | 1. `PUT /settings` đủ 8 field<br>2. `GET /settings`<br>3. So khớp | Khớp dữ liệu, phones chuẩn hóa | PUT = 200 (`enabled:true`, `0901234567`); GET = 200 có SĐT; khôi phục ban đầu | **PASS** | Evidence API | — |
| **TC-03** | Tự động | Gửi thử cảnh báo | Đã cấu hình ít nhất 1 SĐT | 1. `POST /settings/test`<br>2. Kiểm tra `List<Delivery>` | Trả delivery SENT/FAILED, có channel/recipient/sent | POST = 200; `SMS_FLASH` `sent:false` + error "Chưa cấu hình nhà cung cấp SMS" (môi trường), recipient `090****567` | **PASS** | Evidence API | — |
| **TC-04** | Tự động | Acknowledge feedback (URGENT_ACK) | Có feedback khẩn cấp | 1. `POST .../{feedbackId}/acknowledge`<br>2. `GET ...?openOnly=false` | `acknowledgedAt` không null, có `URGENT_ACK` | Chưa chạy trên feedback thật (tránh sửa dữ liệu); spec dùng UUID giả | **BLOCKED** | — | — |
| **TC-05** | Tự động | Validation SĐT không hợp lệ | Quản lý, token thật | 1. `PUT /settings` phones=["abc"] | 400 `URGENT_PHONE_INVALID`, không lưu | PUT = 400 `URGENT_PHONE_INVALID` | **PASS** | Evidence API | — |
| **TC-06** | Tự động | Lọc theo chi nhánh | Có dữ liệu nhiều chi nhánh | 1. `GET` branch A<br>2. `GET` branch B | Danh sách đúng chi nhánh, không lẫn | Chỉ 1 chi nhánh trong phiên (`eb66fee8...`) = 200; branch giả không tồn tại | **BLOCKED** | — | — |
| **TC-07** | Tự động | SĐT khách được mask | Có cảnh báo có SĐT | 1. `GET /urgent-alerts`<br>2. Kiểm tra `customerPhone` | Mask `090****567`, không đầy đủ | Alert thật có `customerPhone: null`; không có dữ liệu có SĐT | **BLOCKED** | — | — |
| **TC-08** | Tự động | Hồi quy: mở màn X4-03 | Toàn bộ spec | 1. Mở `/alerts/urgent`<br>2. Chụp ảnh, kiểm tra không "Lỗi máy chủ" | Màn render, không lỗi | Màn render; chụp `evidence/TC-08.png` (149KB có nội dung) | **PASS** | `evidence/TC-08.png` | — |

Sau test, settings khôi phục `enabled:false`, `phones:[]`.

---

## 2. Bảng tổng hợp kết quả

- **Tổng số Test Case:** `8`
- **PASS:** `4` (`50%`)
- **BLOCKED:** `4` (`50%`)
- **FAIL:** `0` (`0%`)
- **Bug app thật:** `0`

---

## 3. Danh sách Bug phát hiện

**Không có bug app thật.** Lỗi script:

| Lỗi script | Chi tiết |
|:---|:---|
| Sai route | `/urgent-alerts` → `/alerts/urgent` |
| Tài khoản test không tồn tại | `test@example.com` → 401 |
| Thiếu field payload | Thiếu `smsConfigured`/`voiceConfigured` → 400 |
| Branch ID giả | `test-branch`, `branch-a/b` không tồn tại |
| Timeout 30s | `page.goto` mặc định khi JIT còn nạp |

Không tạo Jira bug theo yêu cầu.

---

## 4. Comment mẫu dán lên Jira (SCRUM-400)

```
Kiểm thử SCRUM-400 (qa-auto, E26.2 X4-03) cập nhật 18/12/2026.

Tổng: 8 TC — PASS 4 | BLOCKED 4 | FAIL 0 | Bug app thật: 0

- TC-01: API list 200 có dữ liệu, màn render
- TC-02: PUT settings đủ 8 field = 200, readback có 0901234567; khôi phục cấu hình
- TC-03: POST /settings/test = 200, SMS_FLASH sent:false do chưa cấu hình provider (môi trường), SĐT mask
- TC-05: PUT phones=["abc"] = 400 URGENT_PHONE_INVALID
- TC-08: màn /alerts/urgent render, ảnh TC-08.png

Lỗi ban đầu là script: sai route, test@example.com không tồn tại (401), thiếu 2 field payload (400), branch ID giả.
BLOCKED: TC-04 (ack dữ liệu thật), TC-06 (chỉ 1 chi nhánh), TC-07 (không có SĐT khách).

Không tạo bug vì không tái phát lỗi app. Link artifacts: testing/SCRUM-400/
```