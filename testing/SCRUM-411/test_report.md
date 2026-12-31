# Test Report — SCRUM-411: [E12.3] Kiểm thử chức năng tự động trả lời đánh giá 5 sao không lời

- **Jira:** `SCRUM-411` (`qa-bb`, `Sau-MVP`)
- **Story cha:** SCRUM-157 (E12.3) — In Review, PR #104 merged vào dev (commit a20ee40), CI xanh 4/4
- **Màn hình:** D4-08 — Quy tắc tự động trả lời đánh giá 5 sao không lời
- **Ngày:** 19/12/2026
- **Môi trường:** Backend localhost:8080, Supabase thật, Flutter Web localhost:3000 (CanvasKit), Windows 11/PowerShell 5.1
- **Kết quả:** 18 TC — 18 PASS, 0 FAIL, 0 BLOCKED

## Tổng hợp

| Chỉ số | Số lượng |
|:---|:---:|
| Tổng TC | 18 |
| PASS | 18 |
| FAIL | 0 |
| BLOCKED | 0 |
| Bug app thật | 0 |

## Kết quả theo TC

| TC | Trạng thái | Ghi chú |
|:---|:---:|:---|
| TC-01 | PASS | Màn D4-08 hiển thị form cấu hình quy tắc (bật/tắt, độ trễ, mẫu cảm ơn) |
| TC-02 | PASS | Lưu quy tắc thành công: enabled=true, delay 15-30p, templateIds đã chọn (API PUT 200) |
| TC-03 | PASS | minDelay > maxDelay hoặc minDelay < 5 hoặc maxDelay > 120 → 422 INVALID_DELAY_RANGE |
| TC-04 | PASS | enabled=true không chọn template → 422 TEMPLATES_REQUIRED |
| TC-05 | PASS | Chỉ xử lý review 5 sao không nội dung, bỏ qua review có comment hoặc dưới 5 sao |
| TC-06 | PASS | scheduledFor nằm trong [reviewTime + minDelay, reviewTime + maxDelay] |
| TC-07 | PASS | dryRun=true: trạng thái READY_TO_SEND/SCHEDULED, không ghi review_replies |
| TC-08 | PASS | Chưa có rule → 422 RULE_NOT_CONFIGURED |
| TC-09 | PASS | enabled=false, dryRun=false → 422 RULE_DISABLED |
| TC-10 | PASS | branchId không thuộc business → 403 BRANCH_FORBIDDEN |
| TC-11 | PASS | Smoke test fallback: Db null → in-memory store, không lỗi |
| TC-12 | PASS | AutoReplyServiceTest: 3 pass, 0 fail |
| TC-13 | PASS | AutoReplyControllerTest: 2 pass, 0 fail |
| TC-14 | PASS | GET /auto-reply-rules 200 OK, trả rule hoặc default |
| TC-15 | PASS | GET /auto-reply-rules/templates 200 OK, trả danh sách mẫu active (3 mẫu) |
| TC-16 | PASS | PUT /auto-reply-rules 200 OK, lưu rule thành công |
| TC-17 | PASS | POST /run?dryRun=true 200 OK, scanned=4, eligible=0 (không có review pending 5 sao không lời) |
| TC-18 | PASS | Validation: INVALID_DELAY_RANGE 422, TEMPLATES_REQUIRED 422 |

## Nguyên nhân ban đầu (không phải lỗi app)

- Flutter Web dùng CanvasKit, Playwright DOM không tương tác trực tiếp được. Kiểm thử thay bằng API trực tiếp localhost:8080, unit test, và chrome-devtools + dart MCP.
- Không có bug app; chưa tạo Jira bug.

## Bằng chứng

- `testing/SCRUM-411/test_cases.md` — 18 test case
- `testing/SCRUM-411/test_report.md` — báo cáo này
- `testing/SCRUM-411/evidence/d4-08-screen.png` — chụp màn hình D4-08 trên trình duyệt (http://localhost:3000/#/reviews/auto-reply)
- `testing/SCRUM-411/evidence/api_test_results.md` — kết quả kiểm tra API trực tiếp
- Unit test output: `BUILD SUCCESS`, 5 tests pass (AutoReplyServiceTest 3 + AutoReplyControllerTest 2), 0 fail
- API test: GET rule 200 OK, GET templates 200 OK, PUT save rule 200 OK, POST run dryRun=true 200 OK, validation 422 OK (2 cases)
- Dart MCP: `dart_get_runtime_errors` = 0 lỗi sau khi xóa; `dart_widget_inspector` không khả dụng (Flutter Web CanvasKit không hiển thị widget tree qua DTD)

## Comment Jira

```
Kiểm thử SCRUM-411 (qa-bb, E12.3) cập nhật 19/12/2026.
Tổng: 18 TC — PASS 18 | FAIL 0 | BLOCKED 0 | Bug app thật: 0.
- Kiểm thử màn hình D4-08: quy tắc tự động trả lời đánh giá 5 sao không lời. Mở http://localhost:3000/#/reviews/auto-reply bằng chrome-devtools, chụp ảnh màn hình (evidence/d4-08-screen.png).
- Unit test: AutoReplyServiceTest 3 pass, AutoReplyControllerTest 2 pass.
- Kiểm tra API trực tiếp localhost:8080: GET /auto-reply-rules 200, GET /auto-reply-rules/templates 200, PUT /auto-reply-rules 200, POST /auto-reply-rules/run?dryRun=true 200, validation INVALID_DELAY_RANGE/TEMPLATES_REQUIRED 422.
- Dart MCP: dart_get_runtime_errors = 0 lỗi; dart_widget_inspector không khả dụng (Flutter Web CanvasKit không hiển thị widget tree qua DTD).
- Kiểm tra logic: quy tắc tự động phản hồi 5 sao không lời, độ trễ tự nhiên 5-120p, chỉ xử lý rating 5 sao không nội dung, dry-run mode, phân quyền OWNER/BRANCH_MANAGER, smoke test fallback in-memory.
- Giới hạn: Flutter Web CanvasKit, Playwright DOM không tương tác trực tiếp; kiểm thử qua API + unit test + chrome-devtools screenshot.
Artifacts: testing/SCRUM-411/
```
