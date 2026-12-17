# Test Cases — SCRUM-326 ([E26.1] qa-wb)

- **Story cha**: SCRUM-183 (E26.1)
- **Task code**: SCRUM-264
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-326-01 | Yêu cầu gọi lại hợp lệ (0909-888.777) | Chuẩn hóa SĐT, đặt urgentCallback=true, urgencyLevel=3, targetScreen=M1-05, publish FeedbackCreatedEvent | **PASS** |
| TC-326-02 | Định dạng SĐT quốc tế +84909888777 | Chấp nhận và lưu chính xác SĐT +84 | **PASS** |
| TC-326-03 | Gửi trùng cùng SĐT (idempotent) | Lưu feedback nhưng KHÔNG publish trùng FeedbackCreatedEvent | **PASS** |
| TC-326-04 | Cập nhật SĐT mới trên feedback IN_PROGRESS | Giữ nguyên trạng thái IN_PROGRESS, cập nhật SĐT mới và publish event mới | **PASS** |
| TC-326-05 | Bỏ trống responseId (null) | Ném IllegalArgumentException báo thiếu responseId | **PASS** |
| TC-326-06 | 7 định dạng SĐT không hợp lệ (null/rỗng/12345/0123456789/+1...) | Từ chối toàn bộ, không ghi DB | **PASS** |
| TC-326-07 | Không tìm thấy SurveyResponse hoặc SurveySession | Ném IllegalArgumentException rõ ràng | **PASS** |
