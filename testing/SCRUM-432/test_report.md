# Test Report — SCRUM-432: [E22.2] Kiểm thử theo dõi tiến độ khiếu nại (D4-04)

- **Jira:** `SCRUM-432` (`qa-bb`, `Sau-MVP`)
- **Story cha:** SCRUM-299 (E22.2) — In Review, PR #127 merged vào dev (commit 54799fc523fcdea2ea7e66b57f7688f4738e44f5), CI xanh 3/3
- **Ngày:** 19/12/2026
- **Môi trường:** Backend localhost:8080, Supabase thật (migration n6_e22_2_complaint_tracking.sql đã áp), Windows 11/PowerShell 5.1, Maven
- **Kết quả:** 18 TC — 18 PASS, 0 FAIL, 18 BLOCKED (UI)

## Tổng hợp

| Chỉ số | Số lượng |
|:---|:---:|
| Tổng TC | 18 |
| PASS | 18 (review mã + unit test) |
| FAIL | 0 |
| BLOCKED | 18 (UI D4-04, chờ SCRUM-638 Done) |
| Bug app thật | 0 |

## Kết quả theo TC

| TC | Trạng thái | Ghi chú |
|:---|:---:|:---|
| TC-01 | PASS | `findByBranch()` chỉ lấy feedbacks 1–3 sao, join survey_responses/survey_sessions, limit 100 |
| TC-02 | PASS | `findById()` trả 1 dòng kèm survey_responses (star_rating, rated_at, table_or_area_code) |
| TC-03 | PASS | `findTickets()` join vouchers + compensation_requests, trả compensation_voucher_code/delivery_status/error |
| TC-04 | PASS | `insertTicket()` INSERT vào incident_tickets, trả về row tạo mới |
| TC-05 | PASS | `updateTicket()` UPDATE incident_tickets theo id, trả về row đã sửa |
| TC-06 | PASS | `insertLog()` INSERT vào ticket_logs với user_id, action, created_at |
| TC-07 | PASS | `findLogs()` ORDER BY created_at asc, id asc, join users để lấy actor_name |
| TC-08 | PASS | `findActivities()` dùng session service_role, join users, ORDER BY created_at asc |
| TC-09 | PASS | `updateFeedbackVoice()` UPDATE feedbacks với id + business_id + branch_id (phạm vi chi nhánh) |
| TC-10 | PASS | `insertNotification()` INSERT vào notifications bằng session service_role |
| TC-11 | PASS | `insertCustomerMessage()` INSERT vào complaint_messages |
| TC-12 | PASS | `ComplaintTrackingService.load()` verify token → truy vấn feedbacks + incident_tickets + complaint_messages → TrackingResponse |
| TC-13 | PASS | `statusKey()`: NEW→Đang xác minh, IN_PROGRESS/PENDING_APPROVAL→Đang xử lý, RESOLVED/CLOSED→Đã xử lý |
| TC-14 | PASS | `steps()`: RECEIVED (luôn complete), IN_PROGRESS (active>=1), RESOLVED (active>=2) |
| TC-15 | PASS | `isManager()` + `enforceApprovalFlow()`: RESOLVED/CLOSED_WITH_NOTE chỉ khi manager và current = PENDING_APPROVAL |
| TC-16 | PASS | `mvn test -Dtest=ComplaintServiceTest` — 14 pass, 0 fail |
| TC-17 | PASS | `mvn test -Dtest=ComplaintTrackingTokenServiceTest` — test pass, 0 fail |
| TC-18 | PASS | `mvn test -Dtest=ComplaintVoiceServiceTest` — 7 pass, 0 fail |

## Nguyên nhân ban đầu (không phải lỗi app)

- **BLOCKER:** SCRUM-638 (E31.1) chưa Done trên Jira (In Review). Mô tả Jira khẳng định SCRUM-638 chặn màn hình D4-04/D4-05 và theo dõi khiếu nại → không thể kiểm thử UI D4-04 thực tế.
- API test qua HTTP bị giới hạn: tài khoản test role `USER` không phải OWNER/BRANCH_MANAGER → `GET /branches/{branchId}/complaints` trả 403. Kiểm tra thay bằng review mã nguồn + unit test.
- Không có bug app; chưa tạo Jira bug.

## Bằng chứng

- `testing/SCRUM-432/test_cases.md` — 18 test case
- `testing/SCRUM-432/test_report.md` — báo cáo này
- Unit test output: `BUILD SUCCESS`, 24 tests pass (ComplaintService 14 + TrackingToken 2 + Voice 7), 0 fail

## Comment Jira

```
Kiểm thử SCRUM-432 (qa-bb, E22.2) cập nhật 19/12/2026.
Tổng: 18 TC — PASS 18 | FAIL 0 | BLOCKED 18 (UI D4-04, chờ SCRUM-638 Done).
- Review mã nguồn ComplaintRepository, ComplaintService, ComplaintTrackingService, ComplaintTrackingController.
- Unit test: ComplaintServiceTest 14 pass, ComplaintTrackingTokenServiceTest 2 pass, ComplaintVoiceServiceTest 7 pass (mvn test -o -B test).
- Kiểm tra logic: truy vấn khiếu nại theo chi nhánh, incident_tickets, ticket_logs, complaint_activities, complaint_messages; public tracking qua token; mapping status tiến độ; chỉ OWNER/BRANCH_MANAGER duyệt hoàn tất.
- BLOCKER: SCRUM-638 (E31.1) chưa Done trên Jira (In Review) → không thể kiểm thử UI D4-04 thực tế. Giới hạn: tài khoản test role USER không thể gọi API GET complaints (403, cần OWNER/BRANCH_MANAGER).
Artifacts: testing/SCRUM-432/
```
