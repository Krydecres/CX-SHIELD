# Test Cases — SCRUM-398: [E26.2] Kiểm thử mã nguồn cảnh báo khẩn gọi lại / SMS Flash (X4-03)

- **Jira Ticket:** `SCRUM-398` (Nhãn: `qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code đối ứng:** `SCRUM-288` (đã In Review)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Nhánh gốc kiểm thử:** `origin/dev`
- **Ngày thực hiện:** `17/12/2026`

---

## 1. Bảng Test Cases chi tiết (Mã nguồn — qa-wb)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
|:---|:---|:---|:---|:---|:---|:---|:---:|:---|:---|
| **TC-01** | Mã nguồn | Rà soát UrgentAlertController: endpoint X4-03, phân quyền, validation, mã lỗi HTTP | `UrgentAlertController.java` | 1. Đọc `GET /.../urgent-alerts` (list)<br>2. Đọc `POST /.../{feedbackId}/acknowledge` (URGENT_ACK)<br>3. Đọc `GET/PUT /.../settings` + `POST /.../settings/test`<br>4. Kiểm tra `@AuthenticationPrincipal Jwt jwt` trên mọi endpoint<br>5. Kiểm tra `guard.requireMember` / `guard.requireManager` | Mọi endpoint yêu cầu JWT; `list`/`acknowledge` dùng `requireMember`; `settings`/`test` dùng `requireManager`; `acknowledge` trả 204 NO_CONTENT; validation trả 400; không có endpoint xóa/tắt | `list`/`acknowledge` dùng `requireMember` (line 38,46); `settings`/`save`/`test` dùng `requireManager` (line 54,60,66); `acknowledge` `@ResponseStatus(HttpStatus.NO_CONTENT)` (line 45); `ApiException.badRequest`/`notFound` dùng cho validation; không có endpoint xóa/tắt | **PASS** | UrgentAlertController.java:23-75 | — |
| **TC-02** | Mã nguồn | Rà soát UrgentAlertService: business logic, normalizePhones, trigger, acknowledge, mask | `UrgentAlertService.java` | 1. Đọc `trigger()`: chỉ gửi khi `isEnabled()`, có settings, phones không rỗng, `wanted` khớp<br>2. Đọc `normalizePhones()`: chuẩn hóa +84/84 → 0, pattern `0\d{9}`, tối đa 5 số<br>3. Đọc `acknowledge()`: kiểm tra `feedbackInBranch`, ghi `URGENT_ACK` vào notifications<br>4. Đọc `mask()`: che SĐT (hiện 3 số đầu + 3 số cuối) | `normalizePhones` chặn số không hợp lệ (ném `ApiException.badRequest`); `trigger` không ném lỗi ra ngoài (catch `RuntimeException`, log); `acknowledge` ném 404 nếu feedback không thuộc chi nhánh; `mask` che nhạy cảm SĐT | `trigger()` (line 159-182): chỉ gửi khi enabled, settings, phones không rỗng, `wanted` khớp; catch RuntimeException, log, không ném ra ngoài; `normalizePhones()` (line 127-151): chuẩn hóa +84/84→0, pattern `0\d{9}`, max 5 số, ném `URGENT_PHONE_INVALID`/`URGENT_PHONE_LIMIT`; `acknowledge()` (line 283-300): kiểm tra `feedbackInBranch` (line 285), ném 404 nếu không thuộc chi nhánh, ghi `URGENT_ACK`; `mask()` (line 267-269): che SĐT (3 số đầu + *** + 3 số cuối) | **PASS** | UrgentAlertService.java:127-308 | — |
| **TC-03** | Mã nguồn | Rà soát UrgentAlertRepository: truy vấn notifications, RLS, lọc theo chi nhánh | `UrgentAlertRepository.java` | 1. Đọc `findAlerts()`: truy vấn `notifications` với `type like 'URGENT_%'`, lọc `branch_id`, `submitted_at >= ?`<br>2. Đọc `insertNotification()`: ghi vào bảng `notifications` qua `db.service()`<br>3. Kiểm tra `feedbackInBranch()`: `select id from feedbacks where id = ? and branch_id = ?`<br>4. Kiểm tra RLS/policy cho bảng `notifications` trong `database/*.sql` | Mọi truy vấn lọc theo `branch_id`; `insertNotification` dùng phiên `service_role` (bypass RLS cho ghi hệ thống); `feedbackInBranch` ngăn truy cập feedback của chi nhánh khác | `findAlerts()` (line 66-98): lọc `f.branch_id = ?`, `submitted_at >= ?`, `type like 'URGENT_%'`; `insertNotification()` (line 58-60): dùng `db.insert(db.service(), "notifications", values)` (service_role); `feedbackInBranch()` (line 101-104): `select id from feedbacks where id = ? and branch_id = ?` | **PASS** | UrgentAlertRepository.java:58-104 | — |
| **TC-04** | Mã nguồn | Kiểm tra validation đầu vào: số điện thoại, settings rỗng, kênh chưa chọn | `UrgentAlertService.saveSettings()`, `normalizePhones()` | 1. Gọi `saveSettings` với `enabled=true`, `phones` rỗng → expect 400 `URGENT_PHONE_REQUIRED`<br>2. Gọi với `enabled=true`, `smsFlash=false`, `voiceCall=false` → expect 400 `URGENT_CHANNEL_REQUIRED`<br>3. Gọi với SĐT sai định dạng (ví dụ "abc", "0123", "+84 123") → expect 400 `URGENT_PHONE_INVALID`<br>4. Gọi với >5 số → expect 400 `URGENT_PHONE_LIMIT` | Tất cả trường hợp trên bị chặn ngay tại Service trước khi lưu DB; trả HTTP 400 kèm mã lỗi tiếng Việt rõ ràng | `saveSettings()` (line 79-103): `phones` rỗng → `URGENT_PHONE_REQUIRED` (line 86-88); `smsFlash=false && voiceCall=false` → `URGENT_CHANNEL_REQUIRED` (line 89-91); `normalizePhones()` (line 127-151): SĐT sai → `URGENT_PHONE_INVALID` (line 141-143); >5 số → `URGENT_PHONE_LIMIT` (line 147-149) | **PASS** | UrgentAlertService.java:79-151 | — |
| **TC-05** | Mã nguồn | Kiểm tra xử lý lỗi gửi cảnh báo: messenger ném SendException, lưu notifications lỗi | `UrgentAlertService.deliver()`, `UrgentMessenger` | 1. Giả lập `messenger.sendFlashSms()` ném `SendException` → expect `delivery.sent=false`, `error` được ghi<br>2. Giả lập `repository.insertNotification()` ném lỗi → expect log lỗi, không ném ra ngoài<br>3. Kiểm tra `notifications.type` = `URGENT_SMS_FLASH` / `URGENT_CALL`, `status` = `SENT` / `FAILED` | Khi gửi thất bại: `delivery.sent=false`, `error_message` lưu vào notifications, `status='FAILED'`; khi lưu notifications thất bại: chỉ log, không ảnh hưởng luồng chính | `deliver()` (line 214-265): `SendException` → `error = ex.getMessage()`, `status='FAILED'` (line 251); `RuntimeException` → `error = "Lỗi hệ thống khi gửi."` (line 240); `insertNotification()` lỗi → log, không ném ra ngoài (line 258-263); `type` = `URGENT_SMS_FLASH` / `URGENT_CALL` (line 247-248) | **PASS** | UrgentAlertService.java:214-265 | — |
| **TC-06** | Mã nguồn | Kiểm tra không lộ khóa bí mật (SUPABASE_SERVICE_ROLE_KEY, token) trong code/log | `urgent/`, `db/Db.java`, commit diff SCRUM-288 | 1. Quét diff git tìm `SERVICE_ROLE`, `sk_`, `secret`, `password`, `Bearer`, `eyJ`<br>2. Kiểm tra lệnh log trong package `urgent/` | Không có secret, token thật hoặc khóa cứng trong mã nguồn và log | Quét toàn bộ package `com.cxshield.backend.urgent`: không có hardcode `SERVICE_ROLE`, `sk_`, `secret`, `password`, `Bearer`, `eyJ`; log chỉ dùng `log.error(...)` với `ex.getClass().getSimpleName()` và `ex.getMessage()` (không lộ secret) | **PASS** | UrgentAlertService.java:179,200,262; UrgentAlertRepository.java | — |
| **TC-07** | Mã nguồn | Chạy unit test backend liên quan (`.\mvnw.cmd test` tại `backend/`) | `backend/src/test/java/com/cxshield/backend/urgent/UrgentAlertServiceTest.java` | 1. Chạy `cd backend; .\mvnw.cmd test "-Dtest=UrgentAlertServiceTest"`<br>2. Kiểm tra BUILD SUCCESS/FAILURE | Tất cả unit test của `UrgentAlertServiceTest` PASS; backend build thành công | Chạy `.\mvnw.cmd test -Dtest=UrgentAlertServiceTest`: **Tests run: 8, Failures: 0, Errors: 0, Skipped: 0**; `BUILD SUCCESS` (2026-12-18 01:53:54) | **PASS** | UrgentAlertServiceTest.java (8 tests) | — |
| **TC-08** | Mã nguồn | Đặt tên và cấu trúc thư mục đúng Coding Conventions | `urgent/` package, file tên | 1. Đối chiếu tên file: `UrgentAlertController.java`, `UrgentAlertService.java`, `UrgentAlertRepository.java`, `UrgentMessenger.java`<br>2. Kiểm tra Javadoc, package naming | Đúng cấu trúc thư mục và quy ước đặt tên dự án | Các file đặt tên đúng chuẩn (UrgentAlertController/Service/Repository/Messenger.java); package `com.cxshield.backend.urgent` đúng quy ước; Javadoc có trên tất cả class chính | **PASS** | backend/src/main/java/com/cxshield/backend/urgent/ | — |

---

## 2. Bảng tổng hợp kết quả

- **Tổng số Test Case:** `8`
- **PASS:** `8` (`100%`)
- **FAIL:** `0` (`0%`)
- **BLOCKED:** `0` (`0%`)
- **NOT RUN:** `0` (`0%`)
- **Số Bug phát hiện:** `0`

---

## 3. Kết quả chạy unit test thực tế

| Lệnh | Kết quả | Chi tiết |
|:---|:---:|:---|
| `.\mvnw.cmd test -Dtest=UrgentAlertServiceTest` | **8/8 PASS** | `BUILD SUCCESS` tại 2026-12-18 01:53:54+07:00 |
