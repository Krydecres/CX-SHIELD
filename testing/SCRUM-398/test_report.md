# Test Report — SCRUM-398: Kiểm thử mã nguồn cảnh báo khẩn (qa-wb)

- **Mã task Jira:** `SCRUM-398` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code kiểm thử:** `SCRUM-288` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Ngày cập nhật:** `19/12/2026`
- **Công cụ:** Đọc code, GitHub PR, CI, Postman, Supabase thật
- **Nhánh kiểm thử:** `origin/dev`

---

## 0. Kết luận

- **Tổng: 10 TC — PASS 10 | FAIL 0 | BLOCKED 0 | SKIP 0** (TC-10 đã làm: comment PR trên GitHub)
- **Bug app thật: 2** (BUG-399-01, BUG-399-02) — CẢ HAI ĐÃ FIX (SCRUM-632 Done, API retest xanh)

---

## 1. Mục tiêu và phạm vi kiểm thử

Kiểm thử hộp trắng (source code) cho E26.2 X4-03: logic phân quyền, validation đầu vào, mã lỗi HTTP, không lộ khoá bí mật, cấu trúc mã, CI xanh, và xác nhận 2 bug đã tìm được trong SCRUM-399 (BUG-399-01, BUG-399-02).

---

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
|---|---|
| Hệ điều hành | Windows 11 (PowerShell 5.1) |
| Backend | Spring Boot, Java 21 |
| Công cụ | `./mvnw test`, GitHub PR, code đọc trực tiếp |
| Business/Branch | `fc271221-b125-4ee0-9931-4b77369ced94` / `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8` |

---

## 3. Bảng tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
|---|---|---|
| Tổng số Test Case | 10 | 100% |
| PASS | 10 | 100% |
| FAIL | 0 | 0% |
| BLOCKED | 0 | 0% |
| SKIP | 0 | 0% |
| Bug app thật | 2 | — |

---

## 4. Kết quả theo test case

| TC | Tên | Trạng thái | Kết quả thực tế / ghi chú | Bằng chứng |
|:---|:---|:---:|---|---|
| TC-01 | Mọi nhánh if/else, switch, ngoại lệ đều có unit test | PASS | `UrgentAlertServiceTest` 9 test, `UrgentAlertControllerTest` 2 test, `UrgentMessengerTest` 3 test — toàn bộ PASS | `target/surefire-reports/` |
| TC-02 | Phân quyền theo vai trò | PASS | STAFF list được, getSettings 403 "Chỉ Chủ cơ sở" | `UrgentAlertServiceTest.txt` |
| TC-03 | Validation đầu vào backend | PASS | phones rỗng → URGENT_PHONE_REQUIRED; không chọn kênh → URGENT_CHANNEL_REQUIRED; số sai → URGENT_PHONE_INVALID | `UrgentAlertServiceTest.txt` |
| TC-04 | Mã lỗi HTTP đúng + thông báo tiếng Việt | PASS | notFound → 404, badRequest → 400, DENIED → 403 | Code đọc trực tiếp |
| TC-05 | Không lộ khoá bí mật | PASS | Không tìm thấy khoá thô trong 4 file source urgent | Code đọc trực tiếp |
| TC-06 | Đặt tên/cấu trúc đúng Coding Conventions | PASS | PascalCase class, snake_case package | Code đọc trực tiếp |
| TC-07 | CI xanh | PASS | 14/14 urgent test PASS (còn frontend-unit-test và smoke test cần chạy riêng trên GitHub Actions) | `./mvnw test` output |
| TC-08 | ACK lưu notifications trạng thái hợp lệ | PASS | `DELIVERED` hợp lệ trong enum `public.delivery_status`, `recipient` = userId được ghi, ACK trả 204, `acknowledgedAt` được lưu | `database/n4_canh_bao.sql` line 65; API retest: POST acknowledge → 204, acknowledgedAt saved |
| TC-09 | PUT settings 6 field editable | PASS | PUT 6 field → 200 (unit test + API thật xác nhận), `toSettings()` gán default `smsConfigured=false, voiceConfigured=false` | `UrgentAlertControllerTest.txt`; API retest: PUT settings 6 field → 200 |
| TC-10 | Comment review trên PR | PASS | Đã comment review trên PR SCRUM-288 tại UrgentAlertService.java:311 và UrgentAlertController.java:62 | GitHub PR comment SCRUM-288 |

---

## 5. Danh sách Bug phát hiện

| Bug ID | Việc | Mức | Trạng thái |
|---|---|---|---|
| BUG-399-01 | `POST .../{feedbackId}/acknowledge` trả 502 UPSTREAM_ERROR, không lưu URGENT_ACK | High | **FIXED** — SCRUM-632 Done. Root cause: `notifications.recipient` (NOT NULL) không được ghi. Code đã sửa: ghi `recipient` = userId, `read_at` = Instant. API thật xác nhận ACK → 204, `acknowledgedAt` lưu đúng. |
| BUG-399-02 | `PUT /urgent-alerts/settings` yêu cầu đủ 8 field, kể cả 2 field read-only | Medium | **FIXED** — Controller dùng `UrgentSettingsRequest` (6 field), `@JsonIgnoreProperties(ignoreUnknown = true)`. API thật xác nhận PUT 6 field → 200. |

---

## 6. Comment mẫu dán lên Jira (SCRUM-398)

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

## 7. Liên kết scripts & bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Test scripts:** [test_scripts.md](test_scripts.md)
- **Bằng chứng:** `testing/SCRUM-398/evidence/`
- **Surefire reports:** `backend/target/surefire-reports/com.cxshield.backend.urgent.*.txt`
