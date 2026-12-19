# Test Cases — SCRUM-411: [E12.3] Kiểm thử chức năng tự động trả lời đánh giá 5 sao không lời

- **Jira:** `SCRUM-411` (`qa-bb`, `Sau-MVP`)
- **Story cha:** SCRUM-157 (E12.3) — In Review, PR #104 merged vào dev (commit a20ee40), CI xanh 4/4
- **Màn hình:** D4-08 — Quy tắc tự động trả lời đánh giá 5 sao không lời
- **Branch:** `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`
- **Môi trường:** Backend localhost:8080, Supabase thật, Flutter Web localhost:3000 (CanvasKit), Windows 11/PowerShell 5.1
- **Tài khoản test:** longcuongctb@gmail.com (role có quyền OWNER/BRANCH_MANAGER cho business)

| TC | Tiêu chí | Precondition | Cách kiểm tra | Kết quả mong đợi |
|:---|:---|:---|:---|:---|
| TC-01 | Màn hình D4-08 hiển thị quy tắc tự động trả lời | Đăng nhập quyền OWNER/BRANCH_MANAGER | Mở màn D4-08, xem form cấu hình quy tắc | Hiển thị form bật/tắt, độ trễ min/max, danh sách mẫu cảm ơn |
| TC-02 | Lưu quy tắc tự động trả lời | Có ít nhất 1 mẫu cảm ơn active | Bật quy tắc, chọn độ trễ 15-30p, chọn mẫu cảm ơn, nhấn Lưu | Rule lưu thành công, hiển thị enabled=true, delay 15-30p, templateIds đã chọn |
| TC-03 | Validation độ trễ không hợp lệ | Form cấu hình quy tắc | Nhập minDelay > maxDelay hoặc minDelay < 5 hoặc maxDelay > 120 | Báo lỗi 422 INVALID_DELAY_RANGE, không lưu |
| TC-04 | Validation bật quy tắc cần template | Form cấu hình quy tắc | Bật quy tắc nhưng không chọn mẫu cảm ơn nào | Báo lỗi 422 TEMPLATES_REQUIRED, không lưu |
| TC-05 | Chỉ xử lý review 5 sao không lời | Có review 5 sao có nội dung và 5 sao không nội dung | Chạy quy tắc (POST /run) | Chỉ tạo reply cho review 5 sao không nội dung, bỏ qua review có comment hoặc dưới 5 sao |
| TC-06 | Độ trễ tự nhiên trong khoảng | Quy tắc đã lưu với minDelay/maxDelay | Chạy quy tắc, kiểm tra scheduledFor của mỗi item | scheduledFor nằm trong [reviewTime + minDelay, reviewTime + maxDelay] |
| TC-07 | Dry-run mode không ghi reply | dryRun=true | Chạy quy tắc với dryRun=true | Trạng thái READY_TO_SEND/SCHEDULED, không ghi review_replies |
| TC-08 | Quy tắc chưa cấu hình | Chưa có rule trong auto_reply_rules | Chạy quy tắc khi chưa lưu rule | Trả 422 RULE_NOT_CONFIGURED |
| TC-09 | Quy tắc bị tắt | Rule đã lưu nhưng enabled=false | Chạy quy tắc với dryRun=false | Trả 422 RULE_DISABLED |
| TC-10 | Phân quyền chi nhánh | branchId không thuộc business | Gọi API với branchId của business khác | Trả 403 BRANCH_FORBIDDEN |
| TC-11 | Smoke test mode fallback | Db không khả dụng | Chạy test trong môi trường smoke | Dùng in-memory store, không lỗi |
| TC-12 | Unit test AutoReplyService | Maven project | `mvn test -Dtest=AutoReplyServiceTest` | 3 test pass, 0 fail |
| TC-13 | Unit test AutoReplyController | Maven project | `mvn test -Dtest=AutoReplyControllerTest` | 2 test pass, 0 fail |
| TC-14 | API GET rule trả 200 | Đăng nhập thành viên business | GET /api/v1/businesses/{id}/auto-reply-rules | 200 OK, trả rule hoặc default |
| TC-15 | API GET templates trả 200 | Đăng nhập thành viên business | GET /api/v1/businesses/{id}/auto-reply-rules/templates | 200 OK, trả danh sách mẫu active |
| TC-16 | API PUT save rule trả 200 | Quyền OWNER/BRANCH_MANAGER | PUT /api/v1/businesses/{id}/auto-reply-rules | 200 OK, lưu rule thành công |
| TC-17 | API POST run dryRun trả 200 | Quyền OWNER/BRANCH_MANAGER | POST /api/v1/businesses/{id}/auto-reply-rules/run?dryRun=true | 200 OK, chạy quy tắc không ghi reply |
| TC-18 | API validation trả 422 | Dữ liệu không hợp lệ | PUT với minDelay > maxDelay hoặc enabled=true không có template | 422 INVALID_DELAY_RANGE / TEMPLATES_REQUIRED |

Ghi chú: Flutter Web dùng CanvasKit, Playwright DOM không tương tác trực tiếp được. Kiểm thử chức năng qua API trực tiếp localhost:8080 và unit test. API test thực tế thành công với token có quyền OWNER/BRANCH_MANAGER.
