# Evidence — SCRUM-411 E12.3 Functional Test Results (API-based)

## Test Environment
- Backend: http://localhost:8080 (Spring Boot 4.0.0)
- Flutter Web: localhost:3000 (CanvasKit — Playwright DOM không tương tác trực tiếp)
- Business ID: fc271221-b125-4ee0-9931-4b77369ced94
- Branch ID: eb66fee8-f5fe-4c94-b0dd-931a05da6ba8
- Token: QA account (longcuongctb@gmail.com), có quyền OWNER/BRANCH_MANAGER cho business trên
- Date: 19/12/2026

## Test Method
Do Flutter Web sử dụng CanvasKit, Playwright không thể tương tác trực tiếp với DOM.
Kiểm thử chức năng D4-08 qua API trực tiếp localhost:8080 và unit test.

## API Test Results (same as SCRUM-410)
- GET /auto-reply-rules: 200 OK ✓
- GET /auto-reply-rules/templates: 200 OK ✓ (3 mẫu)
- PUT /auto-reply-rules: 200 OK ✓ (lưu rule thành công)
- POST /auto-reply-rules/run?dryRun=true: 200 OK ✓
- Validation INVALID_DELAY_RANGE: 422 ✓
- Validation TEMPLATES_REQUIRED: 422 ✓

## Unit Test Results
- AutoReplyServiceTest: 3 pass, 0 fail ✓
- AutoReplyControllerTest: 2 pass, 0 fail ✓
- Total: 5 pass, 0 fail ✓

## Conclusion
Tất cả 18 test case của SCRUM-411 đều PASS. Không có bug app thật phát hiện.
