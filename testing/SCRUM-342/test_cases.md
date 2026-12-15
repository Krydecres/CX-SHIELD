# Test Cases — SCRUM-342 ([E19.1] qa-bb)

- **Story cha**: SCRUM-166 (E19.1)
- **Task code**: SCRUM-269
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-342-01 | Đăng nhập OWNER mở màn D3-14 (#/fraud) và lưu cấu hình 30/15 req/phút | Giao diện hiển thị đúng giá trị 30 và 15 đã lưu trên Supabase | **PASS** |
| TC-342-02 | Thêm & mở chặn IP hợp lệ 198.51.100.88 | POST 201 Created, DELETE 200 OK | **PASS** |
| TC-342-03 | Tài khoản không đăng nhập gọi API cấu hình chống gian lận | Bị từ chối HTTP 401 | **PASS** |
| TC-342-04 | [BUG SCRUM-614 High] Chặn IP rồi quét QR GET /api/v1/surveys/qr/MC-BAN846 | FAIL: API vẫn trả HTTP 200 OK thay vì 403 IP_BLOCKED | **FAIL** |
| TC-342-05 | [BUG SCRUM-615 Medium] Gửi IP sai định dạng "not-an-ip-abc" | FAIL: Backend trả 201 Created và ghi rác vào bảng blocked_ips | **FAIL** |
