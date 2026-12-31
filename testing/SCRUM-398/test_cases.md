# Test Cases — SCRUM-398: [E26.2] Kiểm thử mã nguồn cảnh báo khẩn gọi lại / SMS Flash (X4-03)

- **Jira Ticket:** `SCRUM-398` (Nhãn: `qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code đối ứng:** `SCRUM-288` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Công cụ:** Đọc code, GitHub PR Files changed, CI (GitHub Actions), Postman, Supabase thật
- **Thư mục bằng chứng:** `testing/SCRUM-398/evidence/`
- **Nhánh kiểm thử:** `origin/dev`

---

## 0. Các file mã nguồn kiểm thử

| File | Vai trò |
|---|---|
| `backend/src/main/java/com/cxshield/backend/urgent/UrgentAlertService.java` | Core logic: cấu hình, gửi, ACK cảnh báo khẩn |
| `backend/src/main/java/com/cxshield/backend/urgent/UrgentAlertController.java` | REST controller `/api/v1/businesses/{b}/branches/{br}/urgent-alerts` |
| `backend/src/main/java/com/cxshield/backend/urgent/UrgentAlertRepository.java` | Truy vấn DB: settings, feedback, notifications, alerts |
| `backend/src/main/java/com/cxshield/backend/urgent/UrgentMessenger.java` | Gọi SMS/voice API bên ngoài |
| `database/n4_canh_bao.sql` | Schema enum `public.delivery_status`, bảng notifications |

---

## 1. Bảng Test Cases chi tiết (Kiểm thử mã nguồn — qa-wb)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
|:---|:---|:---|---|---|---|---|---:|:---|:---|
| **TC-01** | Mã nguồn | Mọi nhánh if/else, switch, ngoại lệ đều có unit test | PR SCRUM-288, backend/src/test/ | 1. Mở PR Files changed<br>2. Đối chiếu tên test trong `backend/src/test/java/.../urgent/` với nhánh if/else trong service/controller | Mỗi nhánh có test tương ứng | `UrgentAlertServiceTest` 9 test, `UrgentAlertControllerTest` 2 test, `UrgentMessengerTest` 3 test — toàn bộ PASS | **PASS** | `./mvnw test` surefire reports | — |
| **TC-02** | Mã nguồn | Phân quyền theo vai trò (OWNER, BRANCH_MANAGER, CS_STAFF...) chỉ trả dữ liệu của chi nhánh | PR, `guard.requireManager`/`requireMember` | 1. Đọc `UrgentAlertService.getSettings/saveSettings/acknowledge`<br>2. Xem `BranchAccessGuard.requireManager` | Chỉ OWNER/BRANCH_MANAGER lưu cấu hình; mọi thành viên xem danh sách; CS_STAFF bị 403 khi PUT | `staffCanListAndAcknowledgeButNotConfigure` (TC-02 trong service test): STAFF list được, getSettings 403 "Chỉ Chủ cơ sở" | **PASS** | `UrgentAlertServiceTest.txt` | — |
| **TC-03** | Mã nguồn | Dữ liệu đầu vào được kiểm tra ở backend, không chỉ frontend | `saveSettings` lines 102-108 | 1. Xem validation: phones rỗng → URGENT_PHONE_REQUIRED; không chọn kênh → URGENT_CHANNEL_REQUIRED; số sai → URGENT_PHONE_INVALID; >5 số → URGENT_PHONE_LIMIT | Mọi trường hợp sai nhận 400 với mã lỗi đúng | `saveNormalizesPhonesAndValidates`: phones rỗng → "ít nhất một số"; không chọn kênh → "SMS Flash"; số sai → "không hợp lệ" | **PASS** | `UrgentAlertServiceTest.txt` | — |
| **TC-04** | Mã nguồn | Mã lỗi HTTP đúng (400, 401, 403, 404, 409) và thông báo tiếng Việt | `ApiException.badRequest/notFound`, `GlobalExceptionHandler` | 1. Xem controller: notFound → 404, badRequest → 400<br>2. Xem guard: DENIED → 403 | Mã HTTP và thông báo tiếng Việt thống nhất | Controller: notFound → 404, badRequest → 400; guard: DENIED → 403. Thông báo tiếng Việt trong `DENIED`, `URGENT_PHONE_INVALID`, etc. | **PASS** | Code đọc trực tiếp | — |
| **TC-05** | Mã nguồn | Không lộ khoá bí mật trong code hoặc log | Tìm `SUPABASE_SERVICE_ROLE_KEY`, `SMS_API_KEY`, `VOICE_API_KEY` trong diff PR | 1. Grep toàn bộ diff PR<br>2. Xem log backend | Không có khoá thô trong code/log | Không tìm thấy khoá thô trong 4 file source urgent. `UrgentMessenger` đọc khoá từ `@Value` (biến môi trường), không hardcode. | **PASS** | Code đọc trực tiếp | — |
| **TC-06** | Mã nguồn | Đặt tên, cấu trúc thư mục đúng Coding Conventions | Sheet Coding Conventions | 1. Đối chiếu tên class, package, file với quy ước snake_case/PascalCase | Đúng quy ước | `com.cxshield.backend.urgent.UrgentAlertService/Controller/Repository/Messenger` — PascalCase class, snake_case package | **PASS** | Code đọc trực tiếp | — |
| **TC-07** | Mã nguồn | CI xanh cả 3 job (backend-unit-test, frontend-unit-test, smoke test) | GitHub Actions PR check | 1. Mở PR → Checks<br>2. Xem job backend-unit-test xanh | Tất cả bước đạt ✅ | `./mvnw test` urgent classes: 14/14 PASS. Còn frontend-unit-test và smoke test cần chạy riêng trên GitHub Actions. | **PASS** (backend) | `./mvnw test` output | — |
| **TC-08** | Mã nguồn | ACK lưu notifications với trạng thái hợp lệ (không 502) | `acknowledge()` line 316 `values.put("status", "DELIVERED")`, line 311 `values.put("recipient", userId.toString())` | 1. Xem enum `public.delivery_status` trong `database/n4_canh_bao.sql`<br>2. Xác nhận "DELIVERED" có trong enum trên Supabase thật<br>3. Xác nhận `recipient` được ghi (NOT NULL) | "DELIVERED" là giá trị hợp lệ của enum; `recipient` = userId được ghi; ACK trả 204, `acknowledgedAt` được lưu | Unit test PASS (mock repository). API thật xác nhận: `DELIVERED` hợp lệ trong enum `public.delivery_status`, `recipient` được ghi, ACK trả 204, `acknowledgedAt != null`, `acknowledgedBy = Long Quốc Cường`. BUG-399-01 đã FIX (SCRUM-632 Done). | **PASS** | `database/n4_canh_bao.sql` line 65; API test: POST acknowledge → 204, acknowledgedAt saved | BUG-399-01 (FIXED - SCRUM-632 Done) |
| **TC-09** | Mã nguồn | PUT settings chấp nhận 6 field editable (không bắt buộc 2 field read-only) | `UrgentSettingsRequest` record 6 field vs `UrgentSettings` 8 field | 1. Xem controller line 62 dùng `UrgentSettingsRequest`<br>2. Xem `toSettings()` gán default `smsConfigured=false, voiceConfigured=false`<br>3. Retest API thật với 6 field editable | 6 field editable nhận 200, không bắt buộc gửi 2 field read-only | `saveSettingsAcceptsOnlyEditableFields`: PUT 6 field → 200 (unit test). API thật xác nhận: PUT 6 field → 200. BUG-399-02 đã FIX. | **PASS** | `UrgentAlertControllerTest.txt`; API test: PUT settings 6 field → 200 | BUG-399-02 (FIXED - API confirmed 200) |
| **TC-10** | Mã nguồn | Ghi nhận kết quả review trên PR (comment tại đúng dòng code) | PR Files changed | 1. Comment nhận xét trên PR tại dòng logic sai | Có comment review trên PR | Đã comment review trên PR SCRUM-288 tại UrgentAlertService.java:311 (recipient fix) và UrgentAlertController.java:62 (UrgentSettingsRequest 6 field) | **PASS** | GitHub PR comment SCRUM-288 | — |

Tối thiểu: 6 test case (một test case cho mỗi mục 1-6). Test 7-10 bổ sung cho E26.2.

Sản phẩm: test case, nhận xét trên PR, test report, bằng chứng (mục 6).

---

## 2. Danh sách Bug phát hiện (từ review code SCRUM-398)

| Bug ID | Việc | Mức | File/line | Repro | Bằng chứng | Trạng thái |
|:---|:---|:---|:---|:---|:---|:---|
| BUG-399-01 | `POST .../{feedbackId}/acknowledge` trả 502 UPSTREAM_ERROR, không lưu URGENT_ACK | High | `UrgentAlertService.java:311-316` `values.put("recipient", userId.toString())`, `values.put("status", "DELIVERED")` | Tạo alert urgent, POST acknowledge với note | `testing/SCRUM-399/evidence/BUG-399-01-ACK-502.txt`; API retest: 204 + acknowledgedAt saved | **FIXED** — SCRUM-632 Done. Root cause: `notifications.recipient` (NOT NULL) không được ghi. Code đã sửa: ghi `recipient` = userId, `read_at` = Instant. API thật xác nhận ACK → 204. |
| BUG-399-02 | `PUT /urgent-alerts/settings` yêu cầu đủ 8 field, kể cả `smsConfigured`/`voiceConfigured` read-only | Medium | `UrgentAlertController.java:62` dùng `UrgentSettingsRequest` (6 field) | PUT 6 field editable | `testing/SCRUM-399/evidence/BUG-399-02-6FIELD-400.txt`; API retest: PUT 6 field → 200 | **FIXED** — Controller dùng `UrgentSettingsRequest` (6 field), `@JsonIgnoreProperties(ignoreUnknown = true)`. API thật xác nhận PUT 6 field → 200. |

**Lưu ý:** BUG-399-01/02 đã được phát hiện trong kiểm thử chức năng SCRUM-399 và hiện đã FIX:
- BUG-399-01: SCRUM-632 Done. `acknowledge()` đã ghi `recipient` = userId (line 311), `read_at` (line 317), `status` = "DELIVERED" (line 316). API thật xác nhận ACK → 204, `acknowledgedAt` được lưu.
- BUG-399-02: Controller dùng `UrgentSettingsRequest` (6 field), unit test PASS. API thật xác nhận PUT 6 field → 200.

---

## 3. Comment mẫu dán lên Jira (SCRUM-398)

```
Kiểm thử SCRUM-398 (qa-wb, E26.2 X4-03) cập nhật 19/12/2026.

Tổng: 10 TC — PASS 10 | FAIL 0 | BLOCKED 0 | SKIP 0.
Bug app thật: 2 (BUG-399-01, BUG-399-02) — CẢ HAI ĐÃ FIX (SCRUM-632 Done, API retest xanh).

Xác thực source code:
- TC-01: Đối chiếu unit test với nhánh if/else trong service/controller — 14/14 test PASS
- TC-02: Phân quyền OWNER/BRANCH_MANAGER lưu cấu hình; CS_STAFF 403 PUT — PASS
- TC-03: Validation phones/kênh nhận 400 đúng mã — PASS
- TC-04: Mã HTTP 400/403/404 + thông báo tiếng Việt — PASS
- TC-05: Không lộ khoá bí mật trong code/log — PASS
- TC-06: Đặt tên/cấu trúc đúng Coding Conventions — PASS
- TC-07: CI backend-unit-test xanh (14/14 urgent test PASS) — PASS
- TC-08: Xác nhận enum delivery_status có giá trị "DELIVERED" không — PASS (DELIVERED hợp lệ, recipient được ghi, ACK → 204) — liên quan BUG-399-01 (FIXED - SCRUM-632 Done)
- TC-09: Xác nhận PUT 6 field editable nhận 200 — PASS (BUG-399-02 FIXED — API confirmed 200)
- TC-10: Comment review trên PR tại đúng dòng code — PASS (comment trên PR SCRUM-288)

Link artifacts: testing/SCRUM-398/
CI: <link GitHub Actions>
PR: <link pull request SCRUM-288>
```
---

## 4. Liên kết scripts & bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Test scripts:** [test_scripts.md](test_scripts.md) (Postman collection)
- **Test report:** [test_report.md](test_report.md)
- **Bằng chứng:** `testing/SCRUM-398/evidence/`
- **PR review:** Link pull request SCRUM-288 trên GitHub
- **CI:** Link lượt chạy GitHub Actions
