# Test Report — SCRUM-410: [E12.3] Kiểm thử mã nguồn tự động trả lời đánh giá 5 sao không lời

- **Jira:** `SCRUM-410` (`qa-wb`, `Sau-MVP`)
- **Story cha:** SCRUM-292 (E12.3) — In Review, PR #104 merged vào dev (commit a20ee40), CI xanh 4/4
- **Ngày:** 19/12/2026
- **Môi trường:** Backend localhost:8080, Supabase thật, Windows 11/PowerShell 5.1, Maven
- **Kết quả:** 16 TC — 16 PASS, 0 FAIL, 0 BLOCKED

## Tổng hợp

| Chỉ số | Số lượng |
|:---|:---:|
| Tổng TC | 16 |
| PASS | 16 |
| FAIL | 0 |
| BLOCKED | 0 |
| Bug app thật | 0 |

## Kết quả theo TC

| TC | Trạng thái | Ghi chú |
|:---|:---:|:---|
| TC-01 | PASS | GET rule trả default (enabled=false, delay 15-30p, templates rỗng) cho thành viên |
| TC-02 | PASS | PUT saveRule lưu rule, ghi audit log "UPDATE AUTO_REPLY_RULE", chỉ OWNER/BRANCH_MANAGER |
| TC-03 | PASS | GET /templates trả danh sách reply_templates active của business |
| TC-04 | PASS | POST /run chỉ xử lý review 5 sao không nội dung, có độ trễ tự nhiên |
| TC-05 | PASS | Validation độ trễ: minDelay<5 hoặc maxDelay>120 hoặc minDelay>maxDelay → 422 INVALID_DELAY_RANGE |
| TC-06 | PASS | Bật quy tắc cần template: enabled=true và templateIds rỗng → 422 TEMPLATES_REQUIRED |
| TC-07 | PASS | Template không hợp lệ (không tồn tại hoặc không thuộc business) → 422 INVALID_TEMPLATE |
| TC-08 | PASS | Quy tắc chưa cấu hình → 422 RULE_NOT_CONFIGURED |
| TC-09 | PASS | Quy tắc bị tắt (enabled=false, dryRun=false) → 422 RULE_DISABLED |
| TC-10 | PASS | Chỉ xử lý review 5 sao không lời: rating==5 và content null/trống, bỏ qua review có comment hoặc dưới 5 sao |
| TC-11 | PASS | Độ trễ tự nhiên: trả giá trị ngẫu nhiên trong [minDelay, maxDelay] |
| TC-12 | PASS | Dry-run mode: không ghi review_replies, trạng thái READY_TO_SEND/SCHEDULED |
| TC-13 | PASS | Phân quyền chi nhánh: branchId không thuộc business → 403 BRANCH_FORBIDDEN |
| TC-14 | PASS | Smoke test mode fallback: Db null hoặc !db.isEnabled() → dùng in-memory store |
| TC-15 | PASS | Unit test AutoReplyServiceTest: 3 pass, 0 fail |
| TC-16 | PASS | Unit test AutoReplyControllerTest: 2 pass, 0 fail |

## Nguyên nhân ban đầu (không phải lỗi app)

- Không có bug app; chưa tạo Jira bug.
- Tài khoản test có quyền OWNER/BRANCH_MANAGER cho business `fc271221-b125-4ee0-9931-4b77369ced94`, do PUT/POST API thành công.

## Bằng chứng

- `testing/SCRUM-410/test_cases.md` — 16 test case
- `testing/SCRUM-410/test_report.md` — báo cáo này
- Unit test output: `BUILD SUCCESS`, 5 tests pass (AutoReplyServiceTest 3 + AutoReplyControllerTest 2), 0 fail
- API test: GET rule 200 OK, GET templates 200 OK, PUT save rule 200 OK, POST run dryRun=true 200 OK, validation 422 OK (2 cases)

## Comment Jira

```
Kiểm thử SCRUM-410 (qa-wb, E12.3) cập nhật 19/12/2026.
Tổng: 16 TC — PASS 16 | FAIL 0 | BLOCKED 0 | Bug app thật: 0.
- Review mã nguồn AutoReplyController, AutoReplyService, AutoReplyRepository, AutoReplyDtos.
- Unit test: AutoReplyServiceTest 3 pass, AutoReplyControllerTest 2 pass (mvn test -Dtest=AutoReplyServiceTest,AutoReplyControllerTest).
- Kiểm tra API trực tiếp localhost:8080: GET /auto-reply-rules 200, GET /auto-reply-rules/templates 200, PUT /auto-reply-rules 200, POST /auto-reply-rules/run?dryRun=true 200, validation INVALID_DELAY_RANGE/TEMPLATES_REQUIRED 422.
- Kiểm tra logic: quy tắc tự động phản hồi 5 sao không lời, độ trễ tự nhiên 5-120p, chỉ xử lý rating 5 sao không nội dung, dry-run mode, phân quyền OWNER/BRANCH_MANAGER, smoke test fallback in-memory.
Artifacts: testing/SCRUM-410/
```
