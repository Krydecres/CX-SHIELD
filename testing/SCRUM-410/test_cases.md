# Test Cases — SCRUM-410: [E12.3] Kiểm thử mã nguồn tự động trả lời đánh giá 5 sao không lời

- **Jira:** `SCRUM-410` (`qa-wb`, `Sau-MVP`)
- **Story cha:** SCRUM-292 (E12.3) — In Review, PR #104 merged vào dev (commit a20ee40), CI xanh 4/4
- **Branch:** `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`
- **Môi trường:** Backend localhost:8080, Supabase thật, Windows 11/PowerShell 5.1, Maven

| TC | Tiêu chí | Precondition | Cách kiểm tra | Kết quả mong đợi |
|:---|:---|:---|:---|:---|
| TC-01 | Xem quy tắc (GET) | Thành viên cơ sở (bất kỳ role ACTIVE) | Đọc `AutoReplyService.getRule()` → `requireMember()` | Trả rule hoặc default (enabled=false, delay 15-30p, templates rỗng) |
| TC-02 | Lưu quy tắc (PUT) | Chỉ OWNER/BRANCH_MANAGER | Đọc `AutoReplyService.saveRule()` → `requireManager()` | Lưu rule, ghi audit log "UPDATE AUTO_REPLY_RULE" |
| TC-03 | Xem mẫu phản hồi (GET /templates) | Thành viên cơ sở | Đọc `AutoReplyService.listTemplates()` → `requireMember()` | Trả danh sách reply_templates active của business |
| TC-04 | Chạy quy tắc (POST /run) | Chỉ OWNER/BRANCH_MANAGER | Đọc `AutoReplyService.processPending()` → `requireManager()` | Chỉ xử lý review 5 sao không nội dung, có độ trễ tự nhiên |
| TC-05 | Validation độ trễ | `minDelay < 5` hoặc `maxDelay > 120` hoặc `minDelay > maxDelay` | Đọc `saveRule()` validation | Ném 422 INVALID_DELAY_RANGE |
| TC-06 | Bật quy tắc cần template | `enabled=true` và `templateIds` rỗng | Đọc `saveRule()` validation | Ném 422 TEMPLATES_REQUIRED |
| TC-07 | Template không hợp lệ | `templateId` không tồn tại hoặc không thuộc business | Đọc `saveRule()` kiểm tra `findActiveTemplates` | Ném 422 INVALID_TEMPLATE |
| TC-08 | Quy tắc chưa cấu hình | Không có rule trong auto_reply_rules | Đọc `processPending()` | Ném 422 RULE_NOT_CONFIGURED |
| TC-09 | Quy tắc bị tắt | `rule.enabled=false` và `dryRun=false` | Đọc `processPending()` | Ném 422 RULE_DISABLED |
| TC-10 | Chỉ xử lý review 5 sao không lời | `rating == 5` và `content` null/trống | Đọc `isFiveStarRatingOnly()` | Bỏ qua review có comment hoặc dưới 5 sao |
| TC-11 | Độ trễ tự nhiên | `minDelay`, `maxDelay` từ rule | Đọc `pickNaturalDelay()` | Trả giá trị ngẫu nhiên trong [minDelay, maxDelay] |
| TC-12 | Dry-run mode | `dryRun=true` | Đọc `processPending()` | Không ghi review_replies, trạng thái READY_TO_SEND/SCHEDULED |
| TC-13 | Phân quyền chi nhánh | `branchId` không null và không thuộc business | Đọc `verifyBranchBelongs()` | Ném 403 BRANCH_FORBIDDEN |
| TC-14 | Smoke test mode fallback | `Db` null hoặc `!db.isEnabled()` | Đọc `AutoReplyRepository` constructor | Dùng in-memory store (ruleStore, templateStore, reviewStore) |
| TC-15 | Unit test AutoReplyService | `mvn test -Dtest=AutoReplyServiceTest` | Chạy Maven | 3 test pass, 0 fail |
| TC-16 | Unit test AutoReplyController | `mvn test -Dtest=AutoReplyControllerTest` | Chạy Maven | 2 test pass, 0 fail |

Ghi chú: API test qua HTTP bị giới hạn do tài khoản test role `USER`, không phải OWNER/BRANCH_MANAGER. Kiểm tra chủ yếu qua review mã nguồn + unit test.
