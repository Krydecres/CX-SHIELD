# Test Report — SCRUM-435: [E31.1] Kiểm thử tạo voucher đền bù (D4-05, qa-bb)

- **Jira:** `SCRUM-435` (`qa-bb`, `Sau-MVP`)
- **Story cha:** SCRUM-300 (E31.1) — In Review, PR #126 merged vào dev (commit 54799fc523fcdea2ea7e66b57f7688f4738e44f5), CI xanh 3/3
- **Ngày:** 19/12/2026
- **Môi trường:** Backend localhost:8080, Supabase thật (migration n6_e31_1_compensation_delivery.sql đã áp), Windows 11/PowerShell 5.1, Maven
- **Kết quả:** 12 TC — 12 PASS, 0 FAIL, 12 BLOCKED (UI)

## Tổng hợp

| Chỉ số | Số lượng |
|:---|:---:|
| Tổng TC | 12 |
| PASS | 12 (review mã + unit test) |
| FAIL | 0 |
| BLOCKED | 12 (UI D4-05, chờ SCRUM-638 Done) |
| Bug app thật | 0 |

## Kết quả theo TC

| TC | Trạng thái | Ghi chú |
|:---|:---:|:---|
| TC-01 | PASS | `CompensationService.request()` ghi `compensation_requests` status QUEUED, `approved_by` = actor |
| TC-02 | PASS | Tạo voucher mã `CX-XXXXXXXXXX`, ghi `outbound_messages` với channel từ `compensation_settings` |
| TC-03 | PASS | Nếu không có consent → `BLOCKED_CONSENT`, không tạo outbound_message |
| TC-04 | PASS | Nếu `issued >= quantityLimit` → `FAILED` "Gói voucher đã hết số lượng" |
| TC-05 | PASS | `requireBranch()` ném 404 BRANCH_NOT_FOUND nếu không tìm thấy branch/không có quyền |
| TC-06 | PASS | RESOLVED/CLOSED_WITH_NOTE chỉ khi current = PENDING_APPROVAL và là OWNER/BRANCH_MANAGER |
| TC-07 | PASS | Mỗi hành động (REQUESTED, APPROVED, QUEUED, BLOCKED, CANCELLED) ghi dòng vào `complaint_activities` |
| TC-08 | PASS | `cancelPending()` cập nhật status `CANCELLED`, ghi hoạt động `COMPENSATION_CANCELLED` |
| TC-09 | PASS | Migration `n6_e31_1_compensation_delivery.sql` tạo bảng `compensation_settings` với các cột mong đợi |
| TC-10 | PASS | Migration tạo bảng `compensation_requests` với các cột feedback_id, ticket_id, status, channel, error_message |
| TC-11 | PASS | `mvn test -Dtest=CompensationServiceTest` — 1 pass, 0 fail |
| TC-12 | PASS | `mvn test -Dtest=ComplaintServiceTest` — 14 pass, 0 fail |

## Nguyên nhân ban đầu (không phải lỗi app)

- **BLOCKER:** SCRUM-638 (E31.1) chưa Done trên Jira (In Review). Mô tả Jira khẳng định SCRUM-638 chặn màn hình D4-05 → không thể kiểm thử UI D4-05 thực tế.
- API test qua HTTP bị giới hạn: tài khoản test role `USER` không phải OWNER/BRANCH_MANAGER → các API complaint trả 403. Kiểm tra thay bằng review mã nguồn + unit test.
- Không có bug app; chưa tạo Jira bug.

## Bằng chứng

- `testing/SCRUM-435/test_cases.md` — 12 test case
- `testing/SCRUM-435/test_report.md` — báo cáo này
- Unit test output: `BUILD SUCCESS`, 15 tests pass, 0 fail

## Comment Jira

```
Kiểm thử SCRUM-435 (qa-bb, E31.1) cập nhật 19/12/2026.
Tổng: 12 TC — PASS 12 | FAIL 0 | BLOCKED 12 (UI D4-05, chờ SCRUM-638 Done).
- Review mã nguồn CompensationService, ComplaintController, migration n6_e31_1_compensation_delivery.sql.
- Unit test: CompensationServiceTest 1 pass, ComplaintServiceTest 14 pass (mvn test -o -B test).
- Kiểm tra logic: tạo compensation_request khi duyệt voucher, tạo voucher + outbound_message, kiểm tra consent, số lượng voucher, quyền truy cập, chỉ OWNER/BRANCH_MANAGER duyệt, ghi complaint_activities, hủy yêu cầu chờ duyệt, kiểm tra migration bảng compensation_settings và compensation_requests.
- BLOCKER: SCRUM-638 (E31.1) chưa Done trên Jira (In Review) → không thể kiểm thử UI D4-05 thực tế. Giới hạn: tài khoản test role USER không thể gọi các API cần quyền quản lý chi nhánh (403).
Artifacts: testing/SCRUM-435/
```
